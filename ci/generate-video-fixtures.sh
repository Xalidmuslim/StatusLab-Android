#!/usr/bin/env bash
set -euo pipefail
out=app/src/androidTest/assets
mkdir -p "$out"
# Deterministic generated test patterns; no private or licensed media.
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'testsrc2=size=320x240:rate=60:duration=2' -f lavfi -i 'sine=frequency=880:sample_rate=48000:duration=2' -t 2 -c:v libx264 -preset fast -profile:v baseline -level 3.1 -pix_fmt yuv420p -g 60 -c:a aac -b:a 96k -movflags +faststart "$out/h264_60_aac.mp4"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'testsrc2=size=320x240:rate=24:duration=2' -c:v libx265 -preset ultrafast -x265-params 'pools=1:frame-threads=1:log-level=error' -pix_fmt yuv420p -tag:v hvc1 -movflags +faststart "$out/hevc_sdr.mp4"
ffmpeg -hide_banner -loglevel error -y -f lavfi -i 'testsrc2=size=320x240:rate=24:duration=2' -c:v libx265 -preset ultrafast -x265-params 'pools=1:frame-threads=1:log-level=error:hdr10=1:repeat-headers=1' -pix_fmt yuv420p10le -color_primaries bt2020 -color_trc smpte2084 -colorspace bt2020nc -tag:v hvc1 -movflags +faststart "$out/hevc_hdr.mp4"
