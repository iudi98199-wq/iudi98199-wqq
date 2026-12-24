#include <jni.h>

#include <algorithm>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

namespace {

std::mutex model_mutex;
llama_model *model = nullptr;

jstring to_java_string(JNIEnv *env, const std::string &value) {
    return env->NewStringUTF(value.c_str());
}

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_iudi_robloxai_OfflineModelEngine_loadModel(JNIEnv *env, jclass, jstring path) {
    std::lock_guard<std::mutex> lock(model_mutex);
    if (model != nullptr) {
        return JNI_TRUE;
    }

    const char *model_path = env->GetStringUTFChars(path, nullptr);
    if (model_path == nullptr) {
        return JNI_FALSE;
    }

    llama_backend_init();
    llama_model_params params = llama_model_default_params();
    params.n_gpu_layers = 0;
    model = llama_model_load_from_file(model_path, params);
    env->ReleaseStringUTFChars(path, model_path);
    return model == nullptr ? JNI_FALSE : JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_iudi_robloxai_OfflineModelEngine_generate(JNIEnv *env, jclass, jstring prompt, jint max_tokens) {
    std::lock_guard<std::mutex> lock(model_mutex);
    if (model == nullptr) {
        return to_java_string(env, "ERROR:O modelo offline ainda não foi carregado.");
    }

    const char *prompt_chars = env->GetStringUTFChars(prompt, nullptr);
    if (prompt_chars == nullptr) {
        return to_java_string(env, "ERROR:Não foi possível ler a mensagem.");
    }
    const std::string prompt_text(prompt_chars);
    env->ReleaseStringUTFChars(prompt, prompt_chars);

    const llama_vocab *vocab = llama_model_get_vocab(model);
    const int32_t token_count = -llama_tokenize(
        vocab, prompt_text.c_str(), static_cast<int32_t>(prompt_text.size()), nullptr, 0, true, true);
    if (token_count <= 0) {
        return to_java_string(env, "ERROR:Não foi possível preparar a mensagem para o modelo.");
    }
    if (token_count > 1800) {
        return to_java_string(env, "ERROR:A conversa está muito longa para o modelo local. Inicie uma nova conversa.");
    }

    std::vector<llama_token> tokens(static_cast<size_t>(token_count));
    if (llama_tokenize(vocab, prompt_text.c_str(), static_cast<int32_t>(prompt_text.size()),
                       tokens.data(), token_count, true, true) < 0) {
        return to_java_string(env, "ERROR:Não foi possível tokenizar a mensagem.");
    }

    llama_context_params context_params = llama_context_default_params();
    context_params.n_ctx = 2048;
    context_params.n_batch = 2048;
    context_params.n_threads = 4;
    context_params.n_threads_batch = 4;
    llama_context *context = llama_init_from_model(model, context_params);
    if (context == nullptr) {
        return to_java_string(env, "ERROR:Memória insuficiente para iniciar o modelo neste dispositivo.");
    }

    llama_batch batch = llama_batch_init(token_count, 0, 1);
    batch.n_tokens = token_count;
    for (int32_t i = 0; i < token_count; ++i) {
        batch.token[i] = tokens[static_cast<size_t>(i)];
        batch.pos[i] = i;
        batch.n_seq_id[i] = 1;
        batch.seq_id[i][0] = 0;
        batch.logits[i] = i == token_count - 1;
    }

    std::string response;
    llama_sampler *sampler = nullptr;
    if (llama_decode(context, batch) == 0) {
        sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
        llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.25f));
        llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

        const int32_t output_limit = std::min(
            std::clamp(static_cast<int32_t>(max_tokens), 1, 768), 2048 - token_count - 1);
        for (int32_t i = 0; i < output_limit; ++i) {
            const llama_token token = llama_sampler_sample(sampler, context, -1);
            if (llama_vocab_is_eog(vocab, token)) {
                break;
            }
            llama_sampler_accept(sampler, token);

            char piece[512];
            const int32_t piece_size = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, true);
            if (piece_size > 0) {
                response.append(piece, static_cast<size_t>(piece_size));
            }

            batch.n_tokens = 1;
            batch.token[0] = token;
            batch.pos[0] = token_count + i;
            batch.n_seq_id[0] = 1;
            batch.seq_id[0][0] = 0;
            batch.logits[0] = true;
            if (llama_decode(context, batch) != 0) {
                break;
            }
        }
    }

    if (sampler != nullptr) {
        llama_sampler_free(sampler);
    }
    llama_batch_free(batch);
    llama_free(context);

    if (response.empty()) {
        return to_java_string(env, "ERROR:O modelo não conseguiu gerar uma resposta. Tente um pedido mais curto.");
    }
    return to_java_string(env, response);
}
