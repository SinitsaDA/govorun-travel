#include <android/log.h>
#include <jni.h>
#include <unistd.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "common.h"
#include "llama.h"
#include "sampling.h"

#define LOG_TAG "GovorunHyMt"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int DEFAULT_N_CTX = 2048;
constexpr int BATCH_SIZE = 512;
constexpr int OVERFLOW_HEADROOM = 8;

std::mutex g_mutex;
std::atomic<bool> g_cancel{false};
std::atomic<uint64_t> g_cancel_gen{0};
bool g_backend_initialized = false;

bool hymt_abort_cb(void * /*user_data*/) {
    return g_cancel.load(std::memory_order_relaxed);
}

llama_model *g_model = nullptr;
llama_context *g_context = nullptr;
common_batch g_batch;
common_sampler *g_sampler = nullptr;
int g_n_ctx = DEFAULT_N_CTX;

void android_log_cb(enum ggml_log_level level, const char *text, void * /*user_data*/) {
    if (!text) return;
    switch (level) {
        case GGML_LOG_LEVEL_ERROR:
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "%s", text);
            break;
        case GGML_LOG_LEVEL_WARN:
            __android_log_print(ANDROID_LOG_WARN, LOG_TAG, "%s", text);
            break;
        default:
            break;
    }
}

void unload_locked() {
    if (g_sampler) {
        common_sampler_free(g_sampler);
        g_sampler = nullptr;
    }
    g_batch = common_batch();
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

jbyteArray to_utf8_bytes(JNIEnv *env, const std::string &str) {
    const jsize len = static_cast<jsize>(str.size());
    jbyteArray arr = env->NewByteArray(len);
    if (arr && len > 0) {
        env->SetByteArrayRegion(arr, 0, len, reinterpret_cast<const jbyte *>(str.data()));
    }
    return arr;
}

std::string from_utf8_bytes(JNIEnv *env, jbyteArray arr) {
    if (!arr) return {};
    const jsize len = env->GetArrayLength(arr);
    if (len <= 0) return {};
    std::string out(static_cast<size_t>(len), '\0');
    env->GetByteArrayRegion(arr, 0, len, reinterpret_cast<jbyte *>(&out[0]));
    return out;
}

} // namespace

extern "C"
JNIEXPORT void JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeInit(
    JNIEnv *env,
    jclass /*clazz*/,
    jstring jnative_lib_dir
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_backend_initialized) return;

    llama_log_set(android_log_cb, nullptr);

    if (jnative_lib_dir) {
        const char *lib_dir = env->GetStringUTFChars(jnative_lib_dir, nullptr);
        if (lib_dir) {
            LOGI("Loading ggml backends from %s", lib_dir);
            ggml_backend_load_all_from_path(lib_dir);
            env->ReleaseStringUTFChars(jnative_lib_dir, lib_dir);
        }
    }

    llama_backend_init();
    g_backend_initialized = true;
    LOGI("llama.cpp backend initialized");
}

extern "C"
JNIEXPORT jint JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeLoadModel(
    JNIEnv *env,
    jclass /*clazz*/,
    jstring jmodel_path,
    jint n_ctx_req,
    jint n_threads_req
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();

    if (!jmodel_path) return 1;
    const char *model_path = env->GetStringUTFChars(jmodel_path, nullptr);
    if (!model_path) return 1;

    llama_model_params mparams = llama_model_default_params();
    LOGI("Loading HY-MT GGUF model: %s", model_path);
    g_model = llama_model_load_from_file(model_path, mparams);
    env->ReleaseStringUTFChars(jmodel_path, model_path);

    if (!g_model) {
        LOGE("Failed to load GGUF model");
        return 2;
    }

    const int cpu_count = std::max(2, static_cast<int>(sysconf(_SC_NPROCESSORS_ONLN)));
    const int threads = (n_threads_req > 0)
        ? std::clamp(static_cast<int>(n_threads_req), 1, 8)
        : std::clamp(cpu_count - 2, 2, 6);

    const int trained_ctx = llama_model_n_ctx_train(g_model);
    g_n_ctx = (n_ctx_req > 256) ? static_cast<int>(n_ctx_req) : DEFAULT_N_CTX;
    if (trained_ctx > 0 && g_n_ctx > trained_ctx) {
        g_n_ctx = trained_ctx;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = g_n_ctx;
    cparams.n_batch = BATCH_SIZE;
    cparams.n_ubatch = BATCH_SIZE;
    cparams.n_threads = threads;
    cparams.n_threads_batch = threads;

    g_context = llama_init_from_model(g_model, cparams);
    if (!g_context) {
        LOGE("Failed to initialize llama context");
        unload_locked();
        return 3;
    }

    llama_set_abort_callback(g_context, hymt_abort_cb, nullptr);
    g_batch = common_batch(g_context);

    // Low-variance sampling tailored for Hy-MT3-1.8B faithful travel translations
    common_params_sampling sparams;
    sparams.temp = 0.20f;
    sparams.top_p = 0.60f;
    sparams.top_k = 20;
    sparams.penalty_repeat = 1.05f;
    g_sampler = common_sampler_init(g_model, sparams);
    if (!g_sampler) {
        LOGE("Failed to initialize sampler");
        unload_locked();
        return 4;
    }

    LOGI("HY-MT model ready (n_ctx=%d, threads=%d)", g_n_ctx, threads);
    return 0;
}

extern "C"
JNIEXPORT jbyteArray JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeTranslateUtf8(
    JNIEnv *env,
    jclass /*clazz*/,
    jbyteArray jprompt_utf8,
    jint max_tokens
) {
    // Capture cancel generation BEFORE acquiring g_mutex so a cancel fired while queued is never lost
    const uint64_t entry_cancel_gen = g_cancel_gen.load(std::memory_order_acquire);
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_cancel_gen.load(std::memory_order_acquire) != entry_cancel_gen) {
        return to_utf8_bytes(env, "");
    }
    g_cancel.store(false, std::memory_order_release);

    if (!g_model || !g_context || !g_sampler) {
        return to_utf8_bytes(env, "");
    }

    const std::string prompt = from_utf8_bytes(env, jprompt_utf8);
    if (prompt.empty()) {
        return to_utf8_bytes(env, "");
    }

    llama_memory_clear(llama_get_memory(g_context), false);
    common_sampler_reset(g_sampler);

    // parse_special=true so HY-MT1.5 tags (<｜hy_begin▁of▁sentence｜>, <｜hy_User｜>, <｜hy_Assistant｜>)
    // resolve to their exact special token IDs.
    llama_tokens tokens = common_tokenize(g_context, prompt, /*add_special=*/false, /*parse_special=*/true);
    if (tokens.empty()) {
        return to_utf8_bytes(env, "");
    }

    const int max_prompt_tokens = std::max(64, g_n_ctx - OVERFLOW_HEADROOM - 64);
    if (static_cast<int>(tokens.size()) > max_prompt_tokens) {
        LOGW("Prompt truncated from %zu to %d tokens", tokens.size(), max_prompt_tokens);
        tokens.resize(static_cast<size_t>(max_prompt_tokens));
    }

    // Prefill prompt tokens in chunks of BATCH_SIZE
    for (int i = 0; i < static_cast<int>(tokens.size()); i += BATCH_SIZE) {
        if (g_cancel.load(std::memory_order_relaxed)) {
            return to_utf8_bytes(env, "");
        }
        const int chunk = std::min(static_cast<int>(tokens.size()) - i, BATCH_SIZE);
        g_batch.clear();
        for (int j = 0; j < chunk; ++j) {
            const bool want_logit = (i + j == static_cast<int>(tokens.size()) - 1);
            g_batch.add(tokens[static_cast<size_t>(i + j)], i + j, 0, want_logit);
        }
        if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
            LOGE("llama_process prefill failed");
            return to_utf8_bytes(env, "");
        }
    }

    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    int cur_pos = static_cast<int>(tokens.size());
    const int budget = std::min(
        std::max(16, static_cast<int>(max_tokens)),
        std::max(16, g_n_ctx - cur_pos - OVERFLOW_HEADROOM)
    );

    std::string output;
    output.reserve(512);

    for (int step = 0; step < budget; ++step) {
        if (g_cancel.load(std::memory_order_relaxed)) {
            break;
        }

        const llama_token next_id = common_sampler_sample(g_sampler, g_context, -1);
        common_sampler_accept(g_sampler, next_id, true);

        if (llama_vocab_is_eog(vocab, next_id)) {
            break;
        }

        const std::string piece = common_token_to_piece(g_context, next_id);
        output += piece;

        // Safety stop if raw stop marker ever leaks as text
        if (output.find("<｜hy_place") != std::string::npos) {
            const auto pos = output.find("<｜hy_place");
            output.erase(pos);
            break;
        }

        g_batch.clear();
        g_batch.add(next_id, cur_pos++, 0, true);
        if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
            LOGE("llama_process decode failed at step %d", step);
            break;
        }
    }

    return to_utf8_bytes(env, output);
}

extern "C"
JNIEXPORT void JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeCancel(
    JNIEnv * /*env*/,
    jclass /*clazz*/
) {
    g_cancel_gen.fetch_add(1, std::memory_order_acq_rel);
    g_cancel.store(true, std::memory_order_release);
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeIsLoaded(
    JNIEnv * /*env*/,
    jclass /*clazz*/
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return (g_model != nullptr && g_context != nullptr) ? JNI_TRUE : JNI_FALSE;
}

extern "C"
JNIEXPORT void JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeUnload(
    JNIEnv * /*env*/,
    jclass /*clazz*/
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();
}

extern "C"
JNIEXPORT void JNICALL
Java_ru_sinitsada_govorun_travel_translate_HyMtNative_nativeShutdown(
    JNIEnv * /*env*/,
    jclass /*clazz*/
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();
    if (g_backend_initialized) {
        llama_backend_free();
        g_backend_initialized = false;
    }
}
