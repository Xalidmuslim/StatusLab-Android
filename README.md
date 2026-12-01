# StatusLab 0.4.0 Smart Studio (candidate)

Нативный Android-оптимизатор медиафайлов. Kotlin, Compose, Media3 1.8.0. Существующая версия 0.1.0 сохранена в main до проверки кандидата.

- Эвристический выбор битрейта/сцены по метаданным и уменьшенным кадрам; три ручных профиля.
- Копирование совместимых оригиналов без локального перекодирования (метаданные оригинала остаются).
- H.264/AAC, HDR → SDR по возможностям устройства; частота кадров не меняется явно; повторная попытка с пониженным разрешением при ExportException.
- До 20 фото/видео, нарезка 30/60 сек., 9:16 с полями без деформации.
- Мягкая резкость фото и классическое шумоподавление, не AI.
- Предпросмотр, воспроизведение, сравнение первого кадра, ручной импорт полученного статуса для сравнения.
- WhatsApp/Business через Android Intent, сохранение в галерею (API 29+) или системный файл (API 28).
- Foreground service с прогрессом/отменой, уведомления при разрешении, временная история (7 дней, Android может очищать кэш).
- Не требует интернета, не публикует статус автоматически. WhatsApp вправе повторно сжать файл.

CI: Gradle 8.13, JDK 17, Android SDK 36. Запуск `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.
Проверить на устройствах: JPEG/HEIC, 4K HDR/HEVC, 30/60 FPS, вертикальные/горизонтальные видео, пакет/отмена/фон, совместимость WhatsApp и Business, сравнение фактически полученных файлов на втором телефоне. Не обещаем HD, 120 FPS, работу любых кодеков или AI-восстановление без этих проверок.

Фото и видео: раздельные кнопки выбора, независимые настройки качества и фильтров, правильные единицы измерения. Смешанный пакет сохраняет обе группы настроек; обработчик выбирает их по фактическому типу файла.

Studio Pro: отдельные экраны главной, проекта и результата, плавающая навигация, фиксированное действие обработки, компактные технические метрики, расширенные настройки по типу медиа, темы System/Light/Dark с сохранением, отключаемая тактильная отдача, векторный знак. Движок и foreground service не менялись. Реальную плавность и вид проверять на устройстве.

## WhatsApp Adaptive (experimental, 2026-12-01.1)

Separate photo and video profiles, 5–30 MB target per clip; 15 MB default (decimal MB, not an official WhatsApp threshold). 5% overhead reserve, 30/60 FPS caps (no invented frames), H.264 and requested AAC 96/128 kbps, requested 2s keyframes, HDR tone mapping; actual output metadata is inspected. Long clips may exceed a target; one size-retry from original, no endless loop. Smart JPEG starts at 86–95 and reduces in steps to content-dependent floor. Legacy mode available by disabling Adaptive. No guaranteed upload quality or codec success.

WhatsApp Lab: one original, three experimental variants, publish each manually by same route, import the corresponding received file from a second device. Record actual WhatsApp version manually. SSIM/PSNR are approximate luminance measurements on normalized images up to 1080px or three corresponding video timestamps; geometry/duration mismatch rejected, no full-video or color metric. Choose best of at least two measured distinct presets with no fallback or oversize, save locally per media kind/version/route; manual reuse only. Avoid screenshots, edited clips, re-encoded transfers. No WhatsApp API or access to private folders. Calibration is device/content/route dependent, not universal. 

0.4.2: bypass AndroidX ServiceCompat foreground-service type filtering by using the platform overload directly (mediaProcessing API 35+, dataSync API 29–34, legacy API 28). Manifest permissions and targetSdk 36 unchanged. The actual service launch regression uses a resumed MainActivity and a local JPEG; crash log capture happens before the emulator is shut down.

0.4.3: photo quality first. Adaptive JPEG 96–98 (floor 94–96); Detail up to 2560 px and JPEG 98–100 without a size-driven reduction; compatibility up to 1600 px, 94–96 (floor 91–93). Compatible unmodified JPEG can be copied byte-for-byte; the 9:16 option stays 1080×1920 with no upscaling of the contained photo. Photo presets remain experimental for WhatsApp. Profile revision 2026-12-01.2 invalidates old saved calibration. Removed user-visible error diagnostics control; internal crash protection remains. Video encoder and service unchanged.

0.4.4: explicit adaptive photo selection encodes by default; optional JPEG passthrough remains. The 9:16 canvas is 720×1280 / 1080×1920 / 1440×2560 by preset. Original proportions mode never upscales. Result shows the actual JPEG encoder quality (not a measured quality score). Comparison uses two synchronized images, up to 8x pinch zoom, bounded pan, reset, up to 2560 px photo previews. Photo calibration revision 2026-12-01.3; video profiles unchanged.

## 0.4.5 stabilization
- Settings and project URI references saved locally; interrupted job journal allows explicit restart from the beginning (may duplicate completed results; no automatic restart). New completed exports use private files storage; legacy cache files remain accessible. History still has a seven-day retention policy. Unfinished outputs do not appear in history.
- Photo filters use four row buffers instead of two full-frame pixel arrays. Comparison preview size is reduced on low-memory devices, not on capable devices. Full-screen comparison, draggable divider, synchronized pinch/pan and manual adaptive photo JPEG/edge settings.
- Segment timestamps preserved; video output metadata checked against planned size, duration, codec, audio, FPS and HDR, with warnings; warnings/fallback results excluded from automatic Lab recommendations. Generated H.264/AAC, HEVC and HDR fixtures: run `bash ci/generate-video-fixtures.sh` (FFmpeg with libx264/libx265) before connected tests. HEVC/HDR tests skip only when required decoder support is not advertised. Hardware/WhatsApp results still require physical devices.
