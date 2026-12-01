# Offline quality experiments

The app retains native Android Media3. The separate local tool `ci/quality-experiment.py` requires a trusted FFmpeg/ffprobe installation. It is not shipped with the Android APK. No external API or media upload is used. Do not send private media to CI; the workflow tests only generated patterns.

Examples:
```sh
python3 ci/quality-experiment.py prepare original.mp4 candidate.mp4 --mode crf --crf 18
python3 ci/quality-experiment.py prepare original.mp4 two-pass.mp4 --mode two-pass --mbps 8
python3 ci/quality-experiment.py prepare original.jpg candidate.jpg --mode jpeg444 --edge 1920
python3 ci/quality-experiment.py prepare original.jpg candidate.png --mode png --edge 2560
python3 ci/quality-experiment.py compare original.mp4 received-status.mp4
bash ci/test-quality-experiment.sh
```

Preparation uses Lanczos and a bounded edge, libx264 High Profile with CRF or two-pass bitrate, JPEG 4:4:4 or PNG. These are experimental candidates, not WhatsApp constraints. PNG preserves rendered RGB, not original alpha/metadata; JPEG quality scale is FFmpeg's, not Android percent. The comparison checks geometry/duration, normalizes SDR frames to reference cadence and size, computes SHA-256, SSIM, PSNR, and VMAF only if libvmaf is installed. No VMAF score is fabricated when unavailable. Rotation, anamorphic and HDR sources are rejected rather than silently converted. Manual temporal alignment and visual assessment remain necessary. FPS normalization can hide timing differences; inspect both reported source cadences. Real WhatsApp A/B trials must use the same sender, receiver, client version and publication route.

The tool does not integrate a native FFmpeg library into the APK, implement per-scene stitching, perform adaptive CRF search, or prove post-publication gains. Before native integration, review build reproducibility, ABI size, GPL/LGPL obligations and codec patents, verify on actual devices, and measure thermal/memory costs. Local synthetic check ran successfully with FFmpeg supporting libx264, mjpeg 4:4:4, PNG, SSIM and PSNR; that local FFmpeg build lacks libvmaf.
