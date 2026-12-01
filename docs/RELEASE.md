# Release and device validation

Do not publish a debug APK as a production release. The owner must create and securely back up a persistent signing key offline, configure a protected GitHub environment named `release`, and add the environment secrets `ANDROID_SIGNING_KEYSTORE_BASE64`, `ANDROID_SIGNING_STORE_PASSWORD`, `ANDROID_SIGNING_KEY_PASSWORD`, `ANDROID_SIGNING_KEY_ALIAS` and the non-secret variable `ANDROID_SIGNING_CERT_SHA256` (certificate fingerprint). Never commit or paste the key/passwords into a chat. Set required reviewers on the environment when available. Run StatusLab signed release manually only after reviewing CodeQL, OSV, Gitleaks and MobSF reports for the same commit, and after the CI gates pass. The workflow verifies the exact certificate and produces an artifact without publishing automatically. The first release-key installation may require removal of an older differently signed debug APK; save all important media first.

## Physical-device acceptance (not covered by emulator success)

- Xiaomi 13 Ultra / HyperOS / Android 16: cold and warm launch, scroll, transitions, split comparison, pinch and pan, both themes, large font and TalkBack. Record frame timing using Perfetto or adb gfxinfo; report refresh rate separately from actual frame times.
- 20-file mixed batch, 48/50 MP camera photo, panorama, rotated JPEG, transparent PNG, HEIC and wide-gamut photo. Measure peak RSS and time, cancellation, low storage and background processing.
- H.264 / HEVC, SDR/HDR, 24/30/60 FPS, VFR, silent and AAC sources, rotation, 30/60s clipping, actual bitrate and frame count, A/V sync. Confirm all conformance warnings.
- Kill and reopen during processing; restart explicitly; finished exports should remain readable, no pending files should appear in history. Restore settings after rotation and process recreation. Confirm export via gallery and WhatsApp/Business.
- Publish matched photo/video variants to WhatsApp using two devices. Record app versions, route, received files, resolution, SSIM/PSNR, color and visual detail. Repeat with text, fine textures, movement and low light. No guarantee of WhatsApp compression behavior.
- Record thermal state, battery and memory before/after; do not claim 120 FPS without device measurements.

MobSF is a local runner static scan of the unsigned release APK (expected signing-related findings); source and runtime advisory scan coverage are limited. Review all findings and rerun static scan of the signed final APK before public distribution.

First OSV run scanned 104 resolved modules and identified `com.google.guava:guava:33.3.1-android` (GHSA-xxph-c9ww-hj94). A dependency constraint selects the patched 33.7.2-android or later; verify the new resolved graph and full regression. This is a dependency advisory, not proof the app has an exploitable deserialization path.

Repository setup: enable Dependency graph, Dependabot alerts and security updates in GitHub Settings → Advanced Security / Code security. The graph submission currently fails because GitHub reports the graph disabled. This remains a release gate; do not bypass it. After activating it, rerun the security workflow. The first AVC/AAC 60fps split regression unexpectedly used the fallback encoder on API 36; capture StatusLab codec logs to diagnose, and do not weaken the test. The next verification also covers the corrected mutable bitmap test fixture.

## Follow-up verification
Dependency graph submission succeeded after repository owner enabled the graph. The previous release build could not resolve Guava 33.7.2-android; update to the officially published Guava 33.8.0-android (https://github.com/google/guava/releases/tag/v33.8.0), then rerun the resolved runtime OSV audit and both builds. Codec logs from API 34/36 identify ForceAudioEncode.queueInput calling ByteBuffer.put on the shared EMPTY_BUFFER itself. Ignore empty input, preserve nonempty PCM byte-for-byte, and retain the original strict split/30fps AAC integration test. API 34 also reported a muxer watchdog timeout during fallback; this remains subject to verification after the primary fix.
