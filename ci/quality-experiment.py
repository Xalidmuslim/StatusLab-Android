#!/usr/bin/env python3
"""Local, offline experiments; never upload private media. Requires ffmpeg/ffprobe."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
from fractions import Fraction


def run(args, cwd=None):
    p = subprocess.run(args, cwd=cwd, text=True, capture_output=True, check=False)
    if p.returncode:
        raise RuntimeError(f"{args[0]} failed: {p.stderr[-3000:]}")
    return p


def probe(path):
    data = json.loads(run(['ffprobe', '-v', 'error', '-show_streams', '-show_format', '-of', 'json', str(path)]).stdout)
    v = next(s for s in data['streams'] if s['codec_type'] == 'video')
    if any(int(x.get('rotation', 0)) % 360 for x in v.get('side_data_list', [])) or int(v.get('tags', {}).get('rotate', '0')) % 360:
        raise ValueError('Normalize rotation explicitly before this experiment')
    if v.get('color_transfer') in ('smpte2084', 'arib-std-b67'):
        raise ValueError('HDR requires a separately validated tone-mapping experiment')
    if v.get('sample_aspect_ratio') not in (None, 'N/A', '0:1', '1:1'):
        raise ValueError('Only square-pixel sources are supported')
    return dict(width=v['width'], height=v['height'], fps=str(v.get('avg_frame_rate', '0/1')),
                duration=float(v.get('duration', data['format'].get('duration', 0)) or 0),
                codec=v['codec_name'], pixel_format=v.get('pix_fmt'), bytes=path.stat().st_size)


def dims(info, edge):
    scale = min(1., edge / max(info['width'], info['height']))
    return tuple(max(2, int(info[k] * scale) // 2 * 2) for k in ('width', 'height'))


def sha256(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b''):
            h.update(chunk)
    return h.hexdigest()


def prepare(a):
    src, dst = a.source.resolve(), a.output.resolve()
    if dst.exists() or src == dst:
        raise ValueError('Output already exists; choose a fresh filename')
    info = probe(src)
    w, h = dims(info, a.edge)
    common = ['ffmpeg', '-hide_banner', '-loglevel', 'error', '-nostdin', '-n', '-i', str(src),
              '-map', '0:v:0', '-vf', f'scale={w}:{h}:flags=lanczos,setsar=1', '-threads', '2']
    if a.mode in ('jpeg444', 'png'):
        codec = ['-c:v', 'mjpeg', '-pix_fmt', 'yuvj444p', '-q:v', '1'] if a.mode == 'jpeg444' else ['-c:v', 'png', '-pix_fmt', 'rgb24']
        run(common + ['-frames:v', '1', '-an'] + codec + [str(dst)])
    else:
        common += ['-c:v', 'libx264', '-preset', 'slow', '-profile:v', 'high', '-pix_fmt', 'yuv420p']
        audio = ['-map', '0:a:0?', '-c:a', 'aac', '-b:a', '192k', '-movflags', '+faststart']
        if a.mode == 'crf':
            run(common + ['-crf', str(a.crf)] + audio + [str(dst)])
        else:
            with tempfile.TemporaryDirectory() as tmp:
                passlog = str(Path(tmp) / 'x264')
                bitrate = ['-b:v', f'{a.mbps}M', '-passlogfile', passlog]
                first = common.copy(); first[first.index('-n')] = '-y'
                run(first + bitrate + ['-pass', '1', '-an', '-f', 'null', os.devnull])
                run(common + bitrate + ['-pass', '2'] + audio + [str(dst)])
    return {'source': info, 'output': probe(dst), 'mode': a.mode, 'sha256': sha256(dst),
            'note': 'Local candidate only; publish and retrieve manually to measure WhatsApp.'}


def compare(a):
    ref, received = a.reference.resolve(), a.received.resolve()
    x, y = probe(ref), probe(received)
    if abs((x['width'] / x['height']) / (y['width'] / y['height']) - 1) > .025:
        raise ValueError('Different aspect ratio: do not compare a crop with its source')
    if abs(x['duration'] - y['duration']) > max(.5, x['duration'] * .03):
        raise ValueError('Different duration: align the same clip before comparison')
    w, h = dims(x, a.edge)
    fps = Fraction(x['fps']) if x['fps'] not in ('0/0', '0/1') else Fraction(1)
    if fps <= 0 or fps > 120:
        raise ValueError('Unsupported reference cadence')
    filters = run(['ffmpeg', '-hide_banner', '-filters']).stdout
    norm = f'settb=AVTB,setpts=PTS-STARTPTS,scale={w}:{h}:flags=lanczos,setsar=1,fps={fps.numerator}/{fps.denominator},format=yuv420p'
    result = {'reference': x, 'received': y, 'byte_identical': sha256(ref) == sha256(received),
              'normalized_dimensions': [w, h], 'normalized_fps': str(fps),
              'note': 'Aligned normalized sample comparison; check temporal alignment and original cadence separately.'}
    with tempfile.TemporaryDirectory() as tmp:
        for metric in ('ssim', 'psnr', 'libvmaf'):
            if metric == 'libvmaf' and 'libvmaf ' not in filters:
                result['vmaf'] = {'available': False, 'reason': 'FFmpeg build lacks libvmaf'}
                continue
            graph = f'[0:v]{norm}[ref];[1:v]{norm}[dist];[dist][ref]'
            graph += 'libvmaf=log_fmt=json:log_path=vmaf.json:shortest=1' if metric == 'libvmaf' else f'{metric}=shortest=1'
            p = run(['ffmpeg', '-hide_banner', '-nostdin', '-i', str(ref), '-i', str(received),
                     '-filter_complex_threads', '1', '-filter_complex', graph, '-an', '-f', 'null', '-'], cwd=tmp)
            if metric == 'libvmaf':
                result['vmaf'] = {'available': True, 'pooled_metrics': json.loads((Path(tmp) / 'vmaf.json').read_text())['pooled_metrics']}
            else:
                result[metric] = next((line.strip() for line in reversed(p.stderr.splitlines()) if f'Parsed_{metric}_' in line and ('All:' in line or 'average:' in line)), None)
                if result[metric] is None:
                    raise RuntimeError(f'{metric} produced no summary')
    return result


def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest='command', required=True)
    a = sub.add_parser('prepare')
    a.add_argument('source', type=Path); a.add_argument('output', type=Path)
    a.add_argument('--mode', choices=['crf', 'two-pass', 'jpeg444', 'png'], required=True)
    a.add_argument('--edge', type=int, default=1920)
    a.add_argument('--crf', type=int, choices=range(12, 31), default=18)
    a.add_argument('--mbps', type=float, default=8.)
    b = sub.add_parser('compare')
    b.add_argument('reference', type=Path); b.add_argument('received', type=Path)
    b.add_argument('--edge', type=int, default=1080)
    args = p.parse_args()
    if not 64 <= args.edge <= 3840 or (args.command == 'prepare' and not .1 <= args.mbps <= 30):
        p.error('edge 64..3840 and bitrate 0.1..30 Mbps required')
    print(json.dumps(prepare(args) if args.command == 'prepare' else compare(args), ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
