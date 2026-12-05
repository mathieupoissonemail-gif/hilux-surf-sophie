#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define SOPHIE_LOG_TAG "SophieLocalAI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, SOPHIE_LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, SOPHIE_LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_mutex;
llama_model * g_model = nullptr;
llama_context * g_context = nullptr;
bool g_backend_ready = false;

void unload_locked() {
    if (g_context) {
        llama_free(g_context);
        g_context = nullptr;
    }
    if (g_model) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

std::string from_jstring(JNIEnv * env, jstring value) {
    if (!value) return {};
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_sophie_hiluxsurf_SophieLlama_nativeLoadModel(
    JNIEnv * env, jclass, jstring model_path) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const std::string path = from_jstring(env, model_path);
    if (path.empty()) return JNI_FALSE;

    unload_locked();
    if (!g_backend_ready) {
        llama_backend_init();
        g_backend_ready = true;
    }

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    g_model = llama_model_load_from_file(path.c_str(), model_params);
    if (!g_model) {
        LOGE("llama_model_load_from_file failed");
        return JNI_FALSE;
    }

    llama_context_params context_params = llama_context_default_params();
    context_params.n_ctx = 1024;
    context_params.n_batch = 1024;
    context_params.n_ubatch = 256;
    context_params.n_threads = 2;
    context_params.n_threads_batch = 2;
    context_params.offload_kqv = false;

    g_context = llama_init_from_model(g_model, context_params);
    if (!g_context) {
        LOGE("llama_init_from_model failed");
        unload_locked();
        return JNI_FALSE;
    }

    LOGI("Offline model loaded: %s", path.c_str());
    return JNI_TRUE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_sophie_hiluxsurf_SophieLlama_nativeIsLoaded(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return (g_model && g_context) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_sophie_hiluxsurf_SophieLlama_nativeUnloadModel(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    unload_locked();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_sophie_hiluxsurf_SophieLlama_nativeGenerate(
    JNIEnv * env, jclass, jstring system_prompt, jstring user_prompt, jint max_tokens) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_context) return env->NewStringUTF("");

    const std::string system = from_jstring(env, system_prompt);
    const std::string user = from_jstring(env, user_prompt);
    if (user.empty()) return env->NewStringUTF("");

    std::string prompt =
        "<|im_start|>system\n" + system + "<|im_end|>\n" +
        "<|im_start|>user\n" + user + "<|im_end|>\n" +
        "<|im_start|>assistant\n";

    const llama_vocab * vocab = llama_model_get_vocab(g_model);
    llama_memory_clear(llama_get_memory(g_context), true);

    std::vector<llama_token> tokens(std::max<size_t>(prompt.size() + 32, 512));
    int32_t token_count = llama_tokenize(
        vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
        tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    if (token_count < 0) {
        tokens.resize(static_cast<size_t>(-token_count));
        token_count = llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    }
    if (token_count <= 0 || token_count > 900) {
        LOGE("Prompt token count is invalid or too long: %d", token_count);
        return env->NewStringUTF("That message is too long for my phone's offline memory. Could you shorten it?");
    }
    tokens.resize(static_cast<size_t>(token_count));

    llama_batch batch = llama_batch_get_one(tokens.data(), token_count);
    if (llama_decode(g_context, batch) != 0) {
        LOGE("Prompt decode failed for %d prompt tokens (n_batch=1024)", token_count);
        return env->NewStringUTF("");
    }

    llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
    llama_sampler * sampler = llama_sampler_chain_init(sampler_params);
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.90f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.72f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string output;
    const int limit = std::max(32, std::min(220, static_cast<int>(max_tokens)));
    for (int i = 0; i < limit; ++i) {
        const llama_token token = llama_sampler_sample(sampler, g_context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;

        char piece[512];
        const int32_t piece_size = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (piece_size > 0) output.append(piece, static_cast<size_t>(piece_size));

        llama_batch next = llama_batch_get_one(const_cast<llama_token *>(&token), 1);
        if (llama_decode(g_context, next) != 0) break;
        if (output.size() >= 5000) break;
    }

    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}
