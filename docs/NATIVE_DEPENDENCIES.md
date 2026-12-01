# Native codec trial
- libjpeg-turbo 3.2.1, official source archive: https://github.com/libjpeg-turbo/libjpeg-turbo/releases/tag/3.2.1
- Archive SHA-256: c27ad72a68da151177929aa969ae773a2da5ac2af9ce946079314fdac8cece7f (from official GitHub release asset digest)
- Separate CMake ExternalProject, cross compiled with Android NDK 27.2.12479018, PIC static libjpeg linked into private JNI wrapper. SIMD off initially, no TurboJPEG tools, zlib/spng or x264 enabled. No fetched runtime binaries. Licenses and IJG acknowledgement embedded in APK. No change to StatusLab's own licensing.
- JNI only encodes application-owned bounded 4096px RGBA bitmap to private output. Explicit 1x1 sampling on all three JPEG components. No custom decoder. Integration test verifies SOF factors and decoded alternating colored stripes.
- Native dependency is not covered by the Gradle-only OSV inventory. Review upstream security advisories and APK native library analysis; do not treat successful Java dependency audit as a full native security audit.
- Native build and emulator tests must succeed before merging. CRF/two-pass x264 and VMAF not included. x264 + FFmpeg GPL implications require a distribution decision and additional license/patent review.
