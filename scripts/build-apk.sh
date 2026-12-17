#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT_DIR"

echo "==> 1/4 Подготовка исходников и моделей (tinyasr, llama.cpp, sherpa-onnx AAR)..."
bash scripts/prepare-assets.sh

echo "==> 2/4 Сборка libtinyasr.so (arm64-v8a)..."
(
    cd android/tinyasr-jni
    cargo test --release
    cargo ndk -t arm64-v8a --platform 26 -o ../app/src/main/jniLibs build --release
)

echo "==> 3/4 Тесты и сборка GovorunTravel-arm64.apk..."
(
    cd android
    gradle testReleaseUnitTest assembleRelease --no-daemon
)

mkdir -p dist
cp android/app/build/outputs/apk/release/app-release.apk dist/GovorunTravel-arm64.apk
echo "==> 4/4 Готово! APK сохранён в: $ROOT_DIR/dist/GovorunTravel-arm64.apk"
ls -lh dist/GovorunTravel-arm64.apk
