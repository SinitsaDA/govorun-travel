# Контекст проекта Govorun Travel

## Цель
Автономное Android-приложение **«Говорун Тревел»** для полностью офлайн-общения на русском и китайском языках в поездке по Китаю (Санья, Хайнань): живой диалог вдвоём, разговорник с карточками (Мои места, Такси, Меню, Отель, Магазин/торг, Аптека) и офлайн-перевод фотографий меню и вывесок.

## Текущее состояние и следующий шаг
- **Готово (v1.0.0, Android `arm64-v8a`):**
  - Создан отдельный проект `D:\Developer\govorun-travel` с установленными проектными навыками Android / Jetpack Compose / CameraX (`.agents/skills/`).
  - Нативная архитектура: `tinyasr-jni` (двойной ASR RU+ZH), `hymt_jni` (`llama.cpp b13409` + `Tencent HY-MT1.5-1.8B-Q4_K_M.gguf`), `sherpa-onnx v1.13.8` (Piper TTS RU+ZH + системный резерв), `ML Kit Chinese Bundled OCR` + CameraX.
  - Четыре экрана: **Диалог** (режим «Валет» 180°, гигантская табличка), **Карточки** (Санья + Мои места + калькулятор торга ¥↔₽), **Фото** (офлайн OCR меню + перевод), **Модели / Готово** (загрузка всех офлайн-пакетов одной кнопкой и самопроверка).
  - Сборка в GitHub Actions (`SinitsaDA/govorun-travel`, `.github/workflows/build-android.yml`) полностью зелёная (Rust-тесты RU+ZH, Android unit-тесты, `libtinyasr.so`, `libhymt_jni.so`, R8 и релизный `GovorunTravel-arm64.apk`).
  - Релиз `v1.0.0` опубликован в GitHub Releases, код синхронизирован с Gitea (`SinitsaDA/govorun-travel`).
- **Следующий шаг:**
  - Скачать `GovorunTravel-arm64.apk` из GitHub Releases `v1.0.0` на оба Samsung Galaxy S25 Ultra, нажать «Скачать всё для поездки» дома по Wi-Fi, добавить адрес отеля и протестировать в авиарежиме.
