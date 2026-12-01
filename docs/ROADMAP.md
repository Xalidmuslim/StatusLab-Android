# StatusLab staged engineering roadmap

Keep native Kotlin/Compose, offline processing, original media, existing themes, gestures and tests. Do not merge a failing milestone to main. Do not claim quality or frame-rate gains before measuring them.

## 0.4.6 — release stabilization
- Reproduce API 34 AVC/AAC split failure. Logs show two finished 1-second muxes followed by an audio-only stalled attempt. Use the actual video-track timeline rather than the container duration; retain real short visual tails. The API 34 integration test must produce exactly two clips with actual 20–32fps AVC/AAC and no fallback. API 36 must remain green.
- Reject unresolved release dependencies and absent artifacts in the runtime inventory. Run a synthetic positive/negative Gradle inventory test. Audit the same release assembly in the static security job. Keep patched Guava 33.8.0-android; add only the official Maven Central alternate endpoint scoped to com.google.guava if primary cannot resolve. Review MobSF and CodeQL reports; job completion alone is not zero findings.
- Acceptance: debug, unit, lint, API 34/36, dependency graph, OSV, Gitleaks, CodeQL, release static scan. Physical device/signing remain independent gates.

## 0.5.0 — Smart Quality Engine 2.0
- Protect text/graphics, color and detail with optional edge-aware luma sharpening (no halos), avoid unnecessary transcoding, estimate scene complexity at several scales, choose bitrate by content without exceeding budget. Preserve disabled-filter pixel behavior and explicit manual presets. Add synthetic edge/noise/color tests, photo fixtures and codec integration. Version experimental profiles separately; do not silently reuse old calibration.
- No claims about WhatsApp server compression without matched upload/received measurements.

## 0.6.0 — WhatsApp Lab 2.0
- Unprocessed original as control, same route/version/device pair; compare only matching geometry/time. Store repeated trials, luma/edge/color loss, artifact indicators and measured sample cadence, confidence and limitations. Preserve current SSIM/PSNR and invalidate old calibration only on a profile change. Do not select a winner if control is missing or it is not better than control. Real two-device publication is required; offline metrics alone are insufficient.

## 0.7.0 — editor and project history
- Manual crop/fit, selectable 9:16 background, reusable presets, synchronized video comparison with shared playback position and cancellation, local detail-loss visualization, durable projects with original URI grants and finalized export metadata. Verify migration from 0.4.x, process death, deletion and storage cleanup.

## 0.8.0 — measured performance
- Profile cold/warm start, frame timing, decoded memory, codec throughput, temperature and battery on Xiaomi 13 Ultra / Android 16 and lower-end hardware. Test 20-file queues, large/rotated images, variable-rate/HDR video. Request high refresh where supported; report actual frame timing separately. No promise of 120 FPS.

## 0.9.0 / 1.0.0 — release acceptance
- Audit source and signed APK, enforce persistent signing, backups and no secrets in source. Complete physical-device matrix and actual WhatsApp A/B trials. No production release before all gates and findings reviewed. Do not add accounts, ads or cloud uploads.

Status: roadmap accepted; stages 0.5–1.0 not implemented by this stabilization commit.

## 0.5.0-alpha progress (separate experimental branch)
Implemented the optional adaptive photo filter with a common bounded RGB correction derived from luma, hard-edge and chromatic-boundary protection, no local overshoot, and unchanged legacy behavior. Existing switches and row-buffer memory limits are preserved. Photo profile version changed to prevent old calibration reuse. Synthetic unit and instrumentation tests added. This is the first slice of Smart Quality Engine 2.0, not the completed engine; measured WhatsApp quality gains, multi-scale analysis, bitrate refinement and the Lab/editor/performance stages remain unverified or unimplemented.

## 0.6.0-alpha progress (separate experimental branch)
Added manual unprocessed control sharing/import bound to the current session, chroma MAE and reference-edge loss, and SSIM ranking only when at least two valid processed variants beat the unprocessed control (best > control + 0.001). Margin is a numerical heuristic, not validated visual significance. Old calibrations without a baseline are retained on disk but no longer offered as validated. Color/edge metrics are indicative, not OCR, VMAF or complete video/artefact analysis. User must perform real matched two-device WhatsApp publication; no automatic WhatsApp access. Persistent multi-trial history, full video temporal quality, editor and device profiling remain outstanding.

## 0.7.0-alpha first slice
Photo 9:16 fit/fill with horizontal/vertical position, local preview, white/black/graphite/beige/custom color and low-resolution soft background. Fill explicitly allows crop/upscale; source decode capped at 4096px. Named presets/projects (20 each) persist settings and original URI references, with grant checks and delete confirmations. Existing project schema remains backward compatible. Projects do not yet bind outputs or persist result metadata. Video background/crop, synchronized playback, detail map and full history remain next slices. Tests and actual device verification required.

## 0.7.0-alpha second slice
Added optional two-decoder video comparison with shared playback controls, original segment offset, muted original and periodic drift correction. Not frame-accurate; physical-device verification required. Added 720px normalized reference edge-loss map for matching photo compositions (not OCR). Finalized non-lab exports retain original URI/settings/segment metadata via atomic private sidecar, expire with export history, and can reopen original settings or compare after process death if read grant remains. Old exports remain readable but lack metadata; named projects retain source/settings only and do not yet group outputs. No measured FPS or battery claims.

## Performance preparation
The portrait preview now decodes a bounded thumbnail once per source and coalesces slider changes (100ms); preview composition runs on a worker dispatcher. Added ci/device-profile.sh for an explicitly authorized physical device: collects gfxinfo frame timings, memory, battery, thermal state and display information before/after a manual interaction. This is a measurement procedure, not measurement results; 120 FPS and actual performance gains are not established. Separate Perfetto tracing is required for video surface timing and peak memory.

## 0.7.1-alpha photo comparison
Source review confirmed the original and export URI are separately decoded. The previous pinch/divider test used identical images and did not verify actual rendered colors. The new regression uses separately saved red and blue JPEGs, verifies rendered pixels at the two endpoints, and verifies divider state in full screen. Photo comparison adds independent file sizes/resolutions, a bounded RGB error/changed-pixel sample (up to 720 px), optional higher detail decoding (1920–5120px according to memory class), and unsmoothed enlargement above decoded pixel size. Full-screen and inline modes share divider position; no artificial changes to exported images. Same appearance at fit scale is possible, and sampled equality does not prove file equality. Restored original history caption to resolve navigation regression. Remaining Maven rate limits and physical device checks still apply.

## 0.8.0-alpha — Ultra Quality Engine first slice
Separate original JPEG/PNG/MP4 byte-copy mode verified by SHA-256 (no edits/splits, GPS metadata preserved); Max JPEG and PNG up to 3840 long edge with memory guard; Ultra 1080p H.264 up to 8Mbps and Max 4K H.264 up to 24Mbps/60fps, default Media3 VBR and no size target. Existing profiles remain size-limited, selectable up to 60MB; 90-second split supported. PNG is lossless relative to rendered SDR pixels, not original file. Lab optional five variants, HD-chat forwarding route label, actual SHA-256 identity on received files; differing hashes do not prove re-encoding. Manual two-device testing required. Profiles versioned; old calibration not silently applied. Smart remux/cut, Lanczos, JPEG 4:4:4, CRF/two-pass/per-scene software encoder, VMAF and persistent per-device experiment database are subsequent work, not implemented in this slice. Media3 hardware path stays intact. No unofficial APIs, cloud, modified clients or guarantees about WhatsApp.

## Smart Copy / Cut
For compatible SDR AVC/AAC MP4, a separate native Media3 path without effects or forced encoder configuration attempts transmuxing. For segments, enable Media3 1.8.0 experimental trim optimization. Actual ExportResult track conversion reported as TRANSMUXED/PARTIAL/TRANSCODED/UNKNOWN, not assumed lossless. Compatibility is restricted to MP4/SDR/AVC/AAC; other media need normal transcode or Original. Fallback preserves explicit warning. Whole-file remux and PNG/original export integration tests added. Experimental trim behavior still requires device tests; no generic guarantee of exact keyframe cuts or bit identity. Original mode is the only file-level byte copy.

## Experiment journal
Up to 100 local measurements, keyed by session + variant, with sender model, optional receiver model and content label, WhatsApp version, route, profile version, dimensions, metadata FPS, byte count, SSIM, PSNR, color/edge metrics and SHA-256 equality flags. No URI, media or raw hash retained in the journal. Measurements survive process death; a repeated import of the same variant updates its entry. This is recorded evidence, not an automatic universal profile selector. User may clear the journal explicitly.

## Separate software encoder experiment harness
Added offline FFmpeg candidate generation (Lanczos, libx264 CRF and two-pass, JPEG 4:4:4, PNG) and normalized SSIM/PSNR/SHA-256 comparison, optional VMAF when supported. Local generated fixture exercise succeeded; no libvmaf in local installation. CI uses synthetic media only. See docs/QUALITY_EXPERIMENTS.md. These techniques are not embedded into the APK; per-scene adaptation/stitching and real publication testing remain outstanding.

## 0.9.0-alpha media source and comparison defaults
All media input actions (photo/video/mixed, lab original/control/received, result received status) offer Gallery (Android Photo Picker) and Files (SAF). The gallery presents device media, not a forced Xiaomi-specific application; on unsupported Android versions the AndroidX contract may fall back to documents. No broad storage permission added. Existing grant persistence remains. Cancel retains the current selection. Detailed photo comparison is now the default, with existing memory-dependent limit (1920–5120px), true pixel enlargement and optional standard preview. Video comparison unchanged. New UI tests verify explicit choice/cancel and the detail default, in addition to previously verified red/blue pixels.

## Native quality improvements
Optional Lanczos-3 photo downsampling on Android: separable normalized anti-aliasing kernel, premultiplied alpha, bounded source decode and row cache. Existing decoder path unchanged by default, option persists, copies are disabled when requested. This is downsampling of the bounded decoded source, not a guarantee of full-resolution RAW processing. Optional clip-local video complexity analysis samples within each requested segment and replans bitrate/scene only when scene is AUTO and the media is being transcoded. It is not scene-cut detection or independently encoded/stiched scenes inside a clip. New unit and bitmap tests. Native JPEG 4:4:4, libx264 CRF/two-pass and VMAF remain unintegrated; no app relicensing or unverified binary dependency.

## 0.9.1-alpha experimental native JPEG 4:4:4 branch
Added pinned source-built libjpeg-turbo 3.2.1 via CMake ExternalProject and a bounded JNI wrapper; optional JPEG 4:4:4 in Android advanced photo settings, no forced change to old profiles. Sampling verification test and license assets. Native build/security/physical device gates remain. See docs/NATIVE_DEPENDENCIES.md. No x264/FFmpeg GPL code or VMAF bundled yet.
