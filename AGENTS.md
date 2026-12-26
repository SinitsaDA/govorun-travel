# Govorun Travel (Говорун Тревел)

Полностью офлайн голосовой и фото-переводчик **«Русский ↔ Китайский»** для Android на базе движка распознавания речи `dkaraush/tinyasr` (**`27a9038`, ABI v9** — никогда не обновлять на ломающий `39021c5` ABI v10!), нейросети перевода **`Tencent Hy-MT3-1.8B`** (`llama.cpp`), компактной офлайн-озвучки `sherpa-onnx` (**Piper int8**) и встроенного офлайн-OCR иероглифов (Google ML Kit Chinese Bundled).

Создан специально для поездок в Китай (Санья / Хайнань) без интернета, роуминга и VPN, с оптимизацией под современные 64-битные Android-смартфоны (`arm64-v8a`, в т.ч. Samsung Galaxy S25 Ultra).

## Архитектура (v2.0.0)
- **UI и логика:** Kotlin + Jetpack Compose + Material 3 (`ru.sinitsada.govorun.travel`, `minSdk = 26`, `targetSdk = 35`, `arm64-v8a`).
- **Распознавание речи (ASR) и автоязык:** `dkaraush/tinyasr@27a9038` (Rust → `libtinyasr.so`), одновременно загружены `en-ru-uk.tzf`, `zh.tzf`, `silero_vad.onnx` и `tinylid.bin` (~3,7 МБ) — 0 мс переключения, контекстные подсказки (`set_context_phrases`), потоковое чтение с диска (`Models::load_file`) и **авто-диалог без кнопок (Hands-Free)**.
- **Офлайн-переводчик (MT):** `Tencent Hy-MT3-1.8B-Q4_K_M.gguf` (~1,35 ГБ, SHA-256) через встроенный C++ JNI-мост `libhymt_jni.so` (`ggml-org/llama.cpp b13409` с ARM KleidiAI и OpenMP), с поддержкой стиля (`Кратко` / `Вежливо`), глоссария поездки и улучшенного OCR-промпта.
- **Офлайн-озвучка (TTS):** `k2-fsa/sherpa-onnx` (`v1.13.8` static-link AAR) с компактными **Piper int8** моделями (`zh_CN-xiao_ya-medium-int8` ~13 МБ + `ru_RU-irina-medium-int8` ~20 МБ, обе с проверкой SHA-256) + резерв на системный Android `TextToSpeech`.
- **Офлайн-перевод фото и меню (OCR):** встроенный `com.google.mlkit:text-recognition-chinese:16.0.1` + CameraX + зум/интерактивные рамки блюд + автопересчёт цен `¥ → ₽`.
- **Пиньинь:** системный `android.icu.text.Transliterator("Han-Latin")` (0 МБ).
- **Подпись APK:** переиспользует постоянные секреты подписи основного Говоруна (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`). Релизные сборки по тегам `v*` падают с ошибкой, если секреты не заданы.

## Правила проекта
- Не коммитить скачанные модели, бинарные `.so`/`.aar`/`.apk`, ключи `.jks` и исходники сторонних репозиториев (`vendor/`, `dist/`, `android/app/libs/*.aar`, `android/app/src/main/assets/models/`, `android/app/src/main/jniLibs/`).
- После каждого законченного этапа — коммит на русском и проверка отправки в `gitea` и `github`.
- Ключи подписи, токены и личные данные не хранить в репозитории.
