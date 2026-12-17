# Govorun Travel (Говорун Тревел)

Полностью офлайн голосовой и фото-переводчик **«Русский ↔ Китайский»** для Android на базе движка распознавания речи `dkaraush/tinyasr`, нейросети перевода `Tencent HY-MT1.5-1.8B` (`llama.cpp`), офлайн-озвучки `sherpa-onnx` (Piper) и встроенного офлайн-OCR иероглифов (Google ML Kit Chinese Bundled).

Создан специально для поездок в Китай (Санья / Хайнань) без интернета, роуминга и VPN, с оптимизацией под современные 64-битные Android-смартфоны (`arm64-v8a`, в т.ч. Samsung Galaxy S25 Ultra).

## Архитектура
- **UI и логика:** Kotlin + Jetpack Compose + Material 3 (`ru.sinitsada.govorun.travel`, `minSdk = 26`, `targetSdk = 35`, `arm64-v8a`).
- **Распознавание речи (ASR):** `dkaraush/tinyasr` (Rust → `libtinyasr.so`), одновременно загружены обе модели `en-ru-uk.tzf` и `zh.tzf` + `silero_vad.onnx` (вшиты в APK, 0 мс переключения между языками).
- **Офлайн-переводчик (MT):** `Tencent HY-MT1.5-1.8B-Q4_K_M.gguf` (~1,13 ГБ) через встроенный C++ JNI-мост `libhymt_jni.so` (`ggml-org/llama.cpp` с ARM KleidiAI и OpenMP).
- **Офлайн-озвучка (TTS):** `k2-fsa/sherpa-onnx` (`v1.13.8` static-link AAR) с моделями Piper (`ru_RU-irina-medium` + `zh_CN-huayan-medium`) + автоматический резерв на системный Android `TextToSpeech`.
- **Офлайн-перевод фото и меню (OCR):** встроенный `com.google.mlkit:text-recognition-chinese:16.0.1` (bundled, без Google Play Services) + CameraX + выбор фото из галереи.
- **Пиньинь:** системный `android.icu.text.Transliterator("Han-Latin")` (0 МБ).

## Правила проекта
- Не коммитить скачанные модели, бинарные `.so`/`.aar`/`.apk` и исходники сторонних репозиториев (`vendor/`, `dist/`, `android/app/libs/*.aar`, `android/app/src/main/assets/models/`, `android/app/src/main/jniLibs/`).
- После каждого законченного этапа — коммит на русском и проверка отправки в `gitea`.
- Ключи подписи, токены и личные данные не хранить в репозитории.
