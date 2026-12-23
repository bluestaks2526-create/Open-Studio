#include <jni.h>
#include <string>
#include <vector>
#include <algorithm>
#include "llama.h"

namespace {
struct Runtime {
    llama_model * model = nullptr;
    llama_context * context = nullptr;
    const llama_vocab * vocab = nullptr;
    ~Runtime() {
        if (context) llama_free(context);
        if (model) llama_model_free(model);
    }
};
void throwJava(JNIEnv * env, const std::string & message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls) env->ThrowNew(cls, message.c_str());
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_openstudio_mobile_LocalLlama_nativeLoadModel(JNIEnv * env, jclass, jstring pathValue) {
    const char * path = env->GetStringUTFChars(pathValue, nullptr);
    if (!path) return 0;
    llama_backend_init();
    auto runtime = new Runtime();
    auto modelParams = llama_model_default_params();
    modelParams.n_gpu_layers = 0;
    runtime->model = llama_model_load_from_file(path, modelParams);
    env->ReleaseStringUTFChars(pathValue, path);
    if (!runtime->model) {
        delete runtime;
        throwJava(env, "llama.cpp не смог открыть GGUF-модель. Проверь файл и свободную память.");
        return 0;
    }
    auto contextParams = llama_context_default_params();
    contextParams.n_ctx = 2048;
    contextParams.n_batch = 512;
    contextParams.n_ubatch = 512;
    contextParams.n_threads = 4;
    contextParams.n_threads_batch = 4;
    contextParams.offload_kqv = false;
    runtime->context = llama_init_from_model(runtime->model, contextParams);
    if (!runtime->context) {
        delete runtime;
        throwJava(env, "Не удалось создать контекст локальной модели.");
        return 0;
    }
    runtime->vocab = llama_model_get_vocab(runtime->model);
    return reinterpret_cast<jlong>(runtime);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_openstudio_mobile_LocalLlama_nativeGenerate(JNIEnv * env, jclass, jlong handle, jstring promptValue, jint maxTokens) {
    auto runtime = reinterpret_cast<Runtime *>(handle);
    if (!runtime || !runtime->context || !runtime->vocab) {
        throwJava(env, "Локальная модель не загружена.");
        return nullptr;
    }
    const char * prompt = env->GetStringUTFChars(promptValue, nullptr);
    if (!prompt) return nullptr;
    std::string input(prompt);
    env->ReleaseStringUTFChars(promptValue, prompt);
    std::vector<llama_token> tokens(std::max<size_t>(input.size() + 16, 128));
    int32_t count = llama_tokenize(runtime->vocab, input.c_str(), static_cast<int32_t>(input.size()),
                                   tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    if (count < 0) {
        tokens.resize(static_cast<size_t>(-count));
        count = llama_tokenize(runtime->vocab, input.c_str(), static_cast<int32_t>(input.size()),
                               tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    }
    if (count <= 0 || count > 1900) {
        throwJava(env, "Слишком длинный запрос для локального режима. Начни новый короткий диалог.");
        return nullptr;
    }
    tokens.resize(static_cast<size_t>(count));
    llama_memory_clear(llama_get_memory(runtime->context), true);
    for (size_t offset = 0; offset < tokens.size(); offset += 256) {
        const size_t chunkSize = std::min<size_t>(256, tokens.size() - offset);
        auto batch = llama_batch_get_one(tokens.data() + offset, static_cast<int32_t>(chunkSize));
        if (llama_decode(runtime->context, batch) != 0) {
            throwJava(env, "Не удалось обработать запрос локальной моделью.");
            return nullptr;
        }
    }
    auto sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    std::string output;
    const int limit = std::clamp(static_cast<int>(maxTokens), 1, 384);
    for (int i = 0; i < limit; ++i) {
        llama_token token = llama_sampler_sample(sampler, runtime->context, -1);
        llama_sampler_accept(sampler, token);
        if (llama_vocab_is_eog(runtime->vocab, token)) break;
        char piece[256];
        int32_t pieceSize = llama_token_to_piece(runtime->vocab, token, piece, sizeof(piece), 0, true);
        if (pieceSize > 0) output.append(piece, static_cast<size_t>(pieceSize));
        if (llama_decode(runtime->context, llama_batch_get_one(&token, 1)) != 0) break;
    }
    llama_sampler_free(sampler);
    return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_openstudio_mobile_LocalLlama_nativeRelease(JNIEnv *, jclass, jlong handle) {
    delete reinterpret_cast<Runtime *>(handle);
}
