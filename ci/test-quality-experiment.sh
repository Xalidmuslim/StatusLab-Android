#!/usr/bin/env bash
set -euo pipefail
tool="$(cd "$(dirname "$0")" && pwd)/quality-experiment.py"
d="$(mktemp -d)"
trap 'rm -rf "$d"' EXIT
ffmpeg -hide_banner -loglevel error -n -f lavfi -i 'testsrc2=size=320x240:rate=30:duration=1' -f lavfi -i 'sine=frequency=880:sample_rate=48000:duration=1' -c:v libx264 -pix_fmt yuv420p -c:a aac "$d/orig.mp4"
python3 "$tool" prepare "$d/orig.mp4" "$d/crf.mp4" --mode crf > "$d/crf.json"
python3 "$tool" prepare "$d/orig.mp4" "$d/2pass.mp4" --mode two-pass --mbps 1 > "$d/2pass.json"
python3 "$tool" prepare "$d/orig.mp4" "$d/photo.jpg" --mode jpeg444 > "$d/jpeg.json"
python3 "$tool" prepare "$d/orig.mp4" "$d/photo.png" --mode png > "$d/png.json"
python3 "$tool" compare "$d/orig.mp4" "$d/crf.mp4" > "$d/metrics.json"
python3 - "$d" <<'PY'
import json, sys
from pathlib import Path
d = Path(sys.argv[1])
def read(name): return json.loads((d / (name + ".json")).read_text())
assert read("jpeg")["output"]["pixel_format"] == "yuvj444p"
assert read("png")["output"]["codec"] == "png"
assert read("crf")["output"]["codec"] == "h264"
assert read("2pass")["output"]["codec"] == "h264"
m = read("metrics")
assert m["ssim"] and m["psnr"] and "available" in m["vmaf"]
assert not m["byte_identical"]
print("Synthetic local encoder/metric experiment passed. VMAF available:", m["vmaf"]["available"])
PY
