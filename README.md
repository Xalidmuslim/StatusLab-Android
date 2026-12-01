# StatusLab

Нативный Android-прототип для подготовки фото и видео к статусам WhatsApp. Kotlin, Jetpack Compose, Media3.

Профили экспериментальные: WhatsApp может дополнительно сжимать файлы. HD не гарантируется. Обработка выполняется локально.

Сборка: GitHub Actions → Android debug build → Artifacts → StatusLab-debug. Локально: Gradle 8.13, JDK 17, Android SDK 36; `gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`.

Проверка на устройстве: выбрать фото и видео, обработать каждым профилем, поделиться в WhatsApp, сравнить опубликованные статусы с обычной публикацией того же файла.
