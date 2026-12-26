#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
VENDOR_DIR="$ROOT_DIR/vendor"
TINYASR_DIR="$VENDOR_DIR/tinyasr"
LLAMA_DIR="$VENDOR_DIR/llama.cpp"
MODELS_DIR="$VENDOR_DIR/models"
ANDROID_DIR="$ROOT_DIR/android"
ANDROID_ASSETS_DIR="$ANDROID_DIR/app/src/main/assets"
ANDROID_MODELS_DIR="$ANDROID_ASSETS_DIR/models"
ANDROID_LIBS_DIR="$ANDROID_DIR/app/libs"

# Pinned commits & versions for reproducible builds.
# IMPORTANT: Stay on tinyasr 27a9038 (ABI v9) — upstream 39021c5 (ABI v10) removes multilingual API!
TINYASR_COMMIT="${TINYASR_COMMIT:-27a9038d667b49350b529dfcadb45c210f98be75}"
LLAMA_CPP_TAG="${LLAMA_CPP_TAG:-b13409}"
SHERPA_ONNX_VERSION="${SHERPA_ONNX_VERSION:-1.13.8}"
SHERPA_AAR_NAME="sherpa-onnx-static-link-onnxruntime-${SHERPA_ONNX_VERSION}.aar"

# Expected Git blob SHA-1 hashes from dkaraush/tinyasr@27a9038
MODEL_EN_RU_UK_BLOB_SHA="b3c9fc7d8f0270eaeae847dfb85d43e81450308f"
MODEL_ZH_BLOB_SHA="ba43ae0609a817720c61a403bf7f7dd3039740b4"
MODEL_VAD_BLOB_SHA="a7c248644718ed29544de783889463a292995045"
MODEL_LID_BLOB_SHA="80dfd7679551ab9c2e8e4319e77810aeadea3dd8"

mkdir -p "$MODELS_DIR" "$ANDROID_MODELS_DIR" "$ANDROID_LIBS_DIR"

verify_git_blob_sha1() {
    local file="$1"
    local expected="$2"
    local actual
    actual="$(git hash-object "$file")"
    if [ "$actual" != "$expected" ]; then
        echo "ERROR: Git blob SHA-1 mismatch for $file!" >&2
        echo "  expected: $expected" >&2
        echo "  actual:   $actual" >&2
        rm -f "$file"
        exit 1
    fi
}

# 1. Fetch dkaraush/tinyasr (pinned to ABI v9 commit 27a9038)
if [ ! -d "$TINYASR_DIR/.git" ]; then
    echo "==> Cloning dkaraush/tinyasr (${TINYASR_COMMIT:0:7})..."
    git clone --depth 1 --filter=blob:none --sparse https://github.com/dkaraush/tinyasr.git "$TINYASR_DIR"
    (
        cd "$TINYASR_DIR"
        git sparse-checkout set --no-cone '/*' '!/*/' '/include/' '/src/'
        git fetch --depth 1 origin "$TINYASR_COMMIT"
        git checkout --detach "$TINYASR_COMMIT"
    )
else
    CURRENT_COMMIT="$(git -C "$TINYASR_DIR" rev-parse HEAD 2>/dev/null || echo "")"
    if [ "$CURRENT_COMMIT" != "$TINYASR_COMMIT" ]; then
        echo "==> Updating dkaraush/tinyasr to ${TINYASR_COMMIT:0:7}..."
        (
            cd "$TINYASR_DIR"
            git sparse-checkout set --no-cone '/*' '!/*/' '/include/' '/src/'
            git fetch --depth 1 origin "$TINYASR_COMMIT"
            git checkout --detach "$TINYASR_COMMIT"
        )
    fi
fi

# 2. Fetch & verify tinyasr RU + ZH + VAD + tinylid models (bundled into APK for 100% offline out-of-the-box)
download_tinyasr_model() {
    local name="$1"
    local expected_blob_sha="$2"
    local dest="$MODELS_DIR/$name"
    if [ ! -f "$dest" ]; then
        echo "==> Downloading $name..."
        curl -fSL --retry 5 --retry-delay 3 --retry-all-errors \
            -o "$dest" "https://raw.githubusercontent.com/dkaraush/tinyasr/${TINYASR_COMMIT}/models/${name}" \
            || curl -fSL --retry 3 --retry-delay 5 --retry-all-errors \
            -o "$dest" "https://github.com/dkaraush/tinyasr/raw/${TINYASR_COMMIT}/models/${name}"
    fi
    verify_git_blob_sha1 "$dest" "$expected_blob_sha"
}

download_tinyasr_model "en-ru-uk.tzf.gz" "$MODEL_EN_RU_UK_BLOB_SHA"
download_tinyasr_model "zh.tzf.gz" "$MODEL_ZH_BLOB_SHA"
download_tinyasr_model "silero_vad.onnx.gz" "$MODEL_VAD_BLOB_SHA"
download_tinyasr_model "tinylid.bin.gz" "$MODEL_LID_BLOB_SHA"

gunzip -kf "$MODELS_DIR/en-ru-uk.tzf.gz"
gunzip -kf "$MODELS_DIR/zh.tzf.gz"
gunzip -kf "$MODELS_DIR/silero_vad.onnx.gz"
gunzip -kf "$MODELS_DIR/tinylid.bin.gz"

rm -f "$ANDROID_MODELS_DIR"/*.gz
cp "$MODELS_DIR/en-ru-uk.tzf" "$ANDROID_MODELS_DIR/en-ru-uk.tzf"
cp "$MODELS_DIR/zh.tzf" "$ANDROID_MODELS_DIR/zh.tzf"
cp "$MODELS_DIR/silero_vad.onnx" "$ANDROID_MODELS_DIR/silero_vad.onnx"
cp "$MODELS_DIR/tinylid.bin" "$ANDROID_MODELS_DIR/tinylid.bin"

# 3. Fetch ggml-org/llama.cpp at pinned tag for offline Hy-MT3-1.8B engine
if [ ! -d "$LLAMA_DIR/.git" ]; then
    echo "==> Cloning ggml-org/llama.cpp (${LLAMA_CPP_TAG})..."
    git clone --depth 1 --branch "$LLAMA_CPP_TAG" https://github.com/ggml-org/llama.cpp.git "$LLAMA_DIR"
else
    echo "==> Ensuring llama.cpp is at ${LLAMA_CPP_TAG}..."
    (
        cd "$LLAMA_DIR"
        git fetch --depth 1 origin "refs/tags/${LLAMA_CPP_TAG}:refs/tags/${LLAMA_CPP_TAG}" || true
        git checkout --detach "$LLAMA_CPP_TAG"
    )
fi

# 4. Fetch sherpa-onnx v1.13.8 static-link Android AAR (keeps espeak-ng working for Piper RU/ZH int8 voices)
SHERPA_AAR_DEST="$ANDROID_LIBS_DIR/$SHERPA_AAR_NAME"
if [ ! -f "$SHERPA_AAR_DEST" ]; then
    echo "==> Downloading ${SHERPA_AAR_NAME}..."
    curl -fSL --retry 5 --retry-delay 3 --retry-all-errors -o "$SHERPA_AAR_DEST" \
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/v${SHERPA_ONNX_VERSION}/${SHERPA_AAR_NAME}"
fi

TINYASR_DATE="$(git -C "$TINYASR_DIR" show -s --format=%cI HEAD 2>/dev/null || date -u +%Y-%m-%dT%H:%M:%SZ)"
cat > "$ANDROID_ASSETS_DIR/TinyASRBuildInfo.json" <<EOF
{
  "tinyasrCommit": "$TINYASR_COMMIT",
  "tinyasrDate": "$TINYASR_DATE",
  "tinyasrAbi": 9,
  "llamaCppTag": "$LLAMA_CPP_TAG",
  "sherpaOnnxVersion": "$SHERPA_ONNX_VERSION",
  "bundledRuModelSha": "$MODEL_EN_RU_UK_BLOB_SHA",
  "bundledZhModelSha": "$MODEL_ZH_BLOB_SHA",
  "bundledVadSha": "$MODEL_VAD_BLOB_SHA",
  "bundledLidSha": "$MODEL_LID_BLOB_SHA"
}
EOF

echo "==> All native sources, ASR/LID/VAD models, and Sherpa-ONNX AAR are ready:"
ls -lh "$ANDROID_MODELS_DIR" "$SHERPA_AAR_DEST" "$ANDROID_ASSETS_DIR/TinyASRBuildInfo.json"
