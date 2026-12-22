// Thin JNI layer over llama.cpp for one job: a short chat completion (system + user message) with
// greedy decoding. The context is an opaque pointer owned by Kotlin; one call at a time per context.
#include <jni.h>
#include <android/log.h>

#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

namespace {

struct Llm {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    const llama_vocab *vocab = nullptr;
    llama_sampler *smpl = nullptr;
    llama_batch_ext *batch = nullptr;
    int n_ctx = 0;
};

constexpr int32_t kBatch = 512;
std::string g_last_error;
std::once_flag g_backend_once;

void log_cb(ggml_log_level level, const char *text, void *) {
    int prio = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
             : level == GGML_LOG_LEVEL_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_DEBUG;
    __android_log_write(prio, "llm_jni", text);
}

std::string bytes_of(JNIEnv *env, jbyteArray arr) {
    if (!arr) return {};
    const jsize n = env->GetArrayLength(arr);
    std::string s(static_cast<size_t>(n), '\0');
    env->GetByteArrayRegion(arr, 0, n, reinterpret_cast<jbyte *>(&s[0]));
    return s;
}

// The prompt the model expects for a system + user exchange, ending where the assistant speaks.
// The model's own chat template when llama.cpp knows it; ChatML (Qwen's) as the fallback.
std::string chat_prompt(const llama_model *model, const std::string &system, const std::string &user) {
    const char *tmpl = llama_model_chat_template(model, nullptr);
    llama_chat_message msgs[2] = {{"system", system.c_str()}, {"user", user.c_str()}};
    if (tmpl) {
        std::vector<char> buf(2 * (system.size() + user.size()) + 1024);
        int n = llama_chat_apply_template(tmpl, msgs, 2, true, buf.data(), (int32_t) buf.size());
        if (n > (int) buf.size()) {
            buf.resize(n + 1);
            n = llama_chat_apply_template(tmpl, msgs, 2, true, buf.data(), (int32_t) buf.size());
        }
        if (n >= 0) return std::string(buf.data(), n);
    }
    return "<|im_start|>system\n" + system + "<|im_end|>\n<|im_start|>user\n" + user +
           "<|im_end|>\n<|im_start|>assistant\n";
}

// Fills the batch with tokens at consecutive positions from pos_0; logits only for the last one.
void batch_set_tokens(llama_batch_ext *batch, const llama_token *tokens, int32_t n, llama_pos pos_0) {
    llama_batch_ext_clear(batch);
    for (int32_t i = 0; i < n; ++i) {
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        const llama_pos pos = pos_0 + i;
        llama_batch_ext_set_pos(batch, idx, &pos);
    }
    llama_batch_ext_set_output_logits(batch, n - 1, true);
}

// Drops an incomplete UTF-8 sequence left at the end when generation stopped mid-character.
void trim_partial_utf8(std::string &s) {
    size_t i = s.size();
    int cont = 0;
    while (i > 0 && cont < 4) {
        unsigned char c = s[--i];
        if ((c & 0xC0) == 0x80) { cont++; continue; }
        int need = (c & 0x80) == 0 ? 1 : (c & 0xE0) == 0xC0 ? 2 : (c & 0xF0) == 0xE0 ? 3 : (c & 0xF8) == 0xF0 ? 4 : 1;
        if (need != cont + 1) s.resize(i);
        return;
    }
}

// Runs [prompt] through the model and returns the reply as UTF-8 bytes, or null on failure (then
// lastError()). Special tokens written in the prompt (<|plamo:tag|>, <|im_start|>) are parsed as
// such, and the vocabulary's BOS is added when its header asks for one.
jbyteArray generate(JNIEnv *env, Llm *llm, const std::string &prompt, jint maxTokens) {
    const int n_prompt = -llama_tokenize(llm->vocab, prompt.c_str(), (int32_t) prompt.size(), nullptr, 0, true, true);
    if (n_prompt <= 0) { g_last_error = "could not tokenize the prompt"; return nullptr; }
    if (n_prompt + maxTokens > llm->n_ctx) { g_last_error = "text too long for the model's context"; return nullptr; }
    std::vector<llama_token> tokens(n_prompt);
    if (llama_tokenize(llm->vocab, prompt.c_str(), (int32_t) prompt.size(), tokens.data(), n_prompt, true, true) < 0) {
        g_last_error = "could not tokenize the prompt";
        return nullptr;
    }

    // every call starts fresh: nothing of the previous text is remembered
    llama_memory_clear(llama_get_memory(llm->ctx), true);
    llama_sampler_reset(llm->smpl);

    // the prompt goes in pieces of at most one batch; only the last piece asks for logits
    llama_pos pos = 0;
    while (pos < n_prompt - kBatch) {
        batch_set_tokens(llm->batch, tokens.data() + pos, kBatch, pos);
        llama_batch_ext_set_output_logits(llm->batch, kBatch - 1, false);
        if (llama_process(llm->ctx, LLAMA_PROCESS_TYPE_DECODE, llm->batch) != 0) {
            g_last_error = "the model failed to read the prompt";
            return nullptr;
        }
        pos += kBatch;
    }
    std::string out;
    int n_tokens = n_prompt - pos;
    batch_set_tokens(llm->batch, tokens.data() + pos, n_tokens, pos);
    char piece[256];
    for (int generated = 0; generated < maxTokens; ) {
        if (llama_process(llm->ctx, LLAMA_PROCESS_TYPE_DECODE, llm->batch) != 0) {
            g_last_error = "the model failed to run";
            return nullptr;
        }
        pos += n_tokens;
        const llama_token id = llama_sampler_sample(llm->smpl, llm->ctx, -1);
        if (llama_vocab_is_eog(llm->vocab, id)) break;
        const int n = llama_token_to_piece(llm->vocab, id, piece, sizeof(piece), 0, true);
        if (n > 0) out.append(piece, n);
        generated++;
        batch_set_tokens(llm->batch, &id, 1, pos);
        n_tokens = 1;
    }
    trim_partial_utf8(out);

    jbyteArray result = env->NewByteArray((jsize) out.size());
    if (!result) { g_last_error = "out of memory"; return nullptr; }
    env->SetByteArrayRegion(result, 0, (jsize) out.size(), reinterpret_cast<const jbyte *>(out.data()));
    return result;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_llamacpp_LlmLib_load(JNIEnv *env, jobject, jstring path, jint threads, jint nCtx) {
    std::call_once(g_backend_once, [] {
        llama_log_set(log_cb, nullptr);
        llama_backend_init();
    });
    const char *p = env->GetStringUTFChars(path, nullptr);
    std::string file(p);
    env->ReleaseStringUTFChars(path, p);

    auto *llm = new Llm();
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    // Read the weights in rather than map the file: ggml repacks the 4-bit weights into its own
    // buffer at load, and with a mapped file both copies sat in memory (5.3 GB peak for a 4B
    // model on a OnePlus 15, against 2.9 GB without repacking). Reading leaves one copy.
    mp.load_mode = LLAMA_LOAD_MODE_NONE;
    llm->model = llama_model_load_from_file(file.c_str(), mp);
    if (!llm->model) {
        g_last_error = "could not load the model file";
        delete llm;
        return 0;
    }
    llama_context_params cp = llama_context_default_params();
    llm->n_ctx = nCtx > 0 ? nCtx : 1024;
    cp.n_ctx = llm->n_ctx;
    // The batch size sets the logits buffer (batch x vocabulary x 4 bytes): with a 150k-word
    // vocabulary, a batch the size of the context cost 1.2 GB. Prompts are fed in pieces this big.
    cp.n_batch = kBatch;
    cp.n_ubatch = kBatch;
    cp.n_threads = threads > 0 ? threads : 4;
    cp.n_threads_batch = cp.n_threads;
    cp.no_perf = true;
    llm->ctx = llama_init_from_model(llm->model, cp);
    if (!llm->ctx) {
        g_last_error = "could not create the model context";
        llama_model_free(llm->model);
        delete llm;
        return 0;
    }
    llm->vocab = llama_model_get_vocab(llm->model);
    llm->smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(llm->smpl, llama_sampler_init_greedy());
    llm->batch = llama_batch_ext_init(llm->ctx);
    return reinterpret_cast<jlong>(llm);
}

JNIEXPORT jstring JNICALL
Java_com_llamacpp_LlmLib_lastError(JNIEnv *env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}

JNIEXPORT void JNICALL
Java_com_llamacpp_LlmLib_free(JNIEnv *, jobject, jlong ptr) {
    auto *llm = reinterpret_cast<Llm *>(ptr);
    if (!llm) return;
    if (llm->batch) llama_batch_ext_free(llm->batch);
    if (llm->smpl) llama_sampler_free(llm->smpl);
    if (llm->ctx) llama_free(llm->ctx);
    if (llm->model) llama_model_free(llm->model);
    delete llm;
}

// A system + user exchange in the model's own chat template. [system] and [user] are UTF-8 bytes,
// so emoji and other four-byte characters survive the trip through JNI.
JNIEXPORT jbyteArray JNICALL
Java_com_llamacpp_LlmLib_complete(JNIEnv *env, jobject, jlong ptr, jbyteArray system, jbyteArray user,
                                  jint maxTokens) {
    auto *llm = reinterpret_cast<Llm *>(ptr);
    if (!llm) { g_last_error = "no model"; return nullptr; }
    return generate(env, llm, chat_prompt(llm->model, bytes_of(env, system), bytes_of(env, user)), maxTokens);
}

// A prompt already in the model's format, for models whose format llama.cpp's template function
// does not know (PLaMo's tags); the caller writes the special tokens into the text.
JNIEXPORT jbyteArray JNICALL
Java_com_llamacpp_LlmLib_completeRaw(JNIEnv *env, jobject, jlong ptr, jbyteArray prompt, jint maxTokens) {
    auto *llm = reinterpret_cast<Llm *>(ptr);
    if (!llm) { g_last_error = "no model"; return nullptr; }
    return generate(env, llm, bytes_of(env, prompt), maxTokens);
}

} // extern "C"
