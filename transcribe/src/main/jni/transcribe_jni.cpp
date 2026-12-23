// Thin JNI layer over transcribe.cpp's C API (the third engine, after whisper.cpp and parakeet.cpp).
//
// One Handle is one loaded model plus a session on it. transcribe.cpp fixes the thread count when a
// session is created, but the keyboard's tuner changes it, so the session is recreated when the count
// changes. That is cheap: the big part, the model, stays loaded.
#include <jni.h>

#include <cstring>
#include <string>
#include <vector>

#include "transcribe.h"
#include "transcribe/langid.h"

namespace {

struct Handle {
    transcribe_model *model = nullptr;
    transcribe_session *session = nullptr;
    int threads = 0;
};

// The reason the last call on this thread failed, for the Kotlin side to read.
thread_local std::string last_error;

bool open_session(Handle *h, int threads) {
    transcribe_session_params sp;
    transcribe_session_params_init(&sp);
    sp.n_threads = threads;
    transcribe_session *s = nullptr;
    const transcribe_status st = transcribe_session_init(h->model, &sp, &s);
    if (st != TRANSCRIBE_OK || !s) {
        last_error = transcribe_status_string(st);
        return false;
    }
    if (h->session) transcribe_session_free(h->session);
    h->session = s;
    h->threads = threads;
    return true;
}

} // namespace

extern "C" {

// Returns 0 on failure; the reason is then available from lastError().
JNIEXPORT jlong JNICALL
Java_com_transcribecpp_TranscribeLib_load(JNIEnv *env, jobject, jstring path, jint threads) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    transcribe_model *model = nullptr;
    // Default load parameters: since transcribe.cpp 0.6.0 the weights are memory-mapped, so they sit
    // in file-backed pages Android can drop and read again rather than memory it charges to the app.
    const transcribe_status st = transcribe_model_load_file(p, nullptr, &model);
    env->ReleaseStringUTFChars(path, p);
    if (st != TRANSCRIBE_OK || !model) {
        last_error = transcribe_status_string(st);
        return 0;
    }
    auto *h = new Handle();
    h->model = model;
    if (!open_session(h, threads > 0 ? threads : 4)) {
        transcribe_model_free(model);
        delete h;
        return 0;
    }
    return reinterpret_cast<jlong>(h);
}

JNIEXPORT jstring JNICALL
Java_com_transcribecpp_TranscribeLib_lastError(JNIEnv *env, jobject) {
    return env->NewStringUTF(last_error.c_str());
}

// What the model can do, as "translate=1;detect=1;languages=en,de,..." for the Kotlin side to parse.
JNIEXPORT jstring JNICALL
Java_com_transcribecpp_TranscribeLib_capabilities(JNIEnv *env, jobject, jlong ptr) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    transcribe_capabilities caps;
    transcribe_capabilities_init(&caps);
    std::string out;
    if (transcribe_model_get_capabilities(h->model, &caps) == TRANSCRIBE_OK) {
        out = std::string("translate=") + (caps.supports_translate ? "1" : "0") +
              ";detect=" + (caps.supports_language_detect ? "1" : "0") + ";languages=";
        for (int i = 0; i < caps.n_languages; i++) {
            if (i) out += ",";
            out += caps.languages[i];
        }
    }
    return env->NewStringUTF(out.c_str());
}

// Returns the text, or null on failure (then lastError()). language: a code like "pt", or null/"auto"
// to let the model detect it. targetLanguage: when set, the task is translation into that language.
JNIEXPORT jstring JNICALL
Java_com_transcribecpp_TranscribeLib_transcribe(JNIEnv *env, jobject, jlong ptr, jint threads,
                                                jfloatArray audio, jstring language,
                                                jstring targetLanguage, jobjectArray vocabulary,
                                                jboolean digits) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    if (threads > 0 && threads != h->threads && !open_session(h, threads)) return nullptr;

    const char *lang = language ? env->GetStringUTFChars(language, nullptr) : nullptr;
    const char *target = targetLanguage ? env->GetStringUTFChars(targetLanguage, nullptr) : nullptr;

    transcribe_run_params rp;
    transcribe_run_params_init(&rp);
    rp.language = (lang && *lang && std::strcmp(lang, "auto") != 0) ? lang : nullptr;
    if (target && *target) {
        rp.task = TRANSCRIBE_TASK_TRANSLATE;
        rp.target_language = target;
    }
    // numbers as figures where the family has the switch (Canary does); set only then, to avoid the warning
    if (transcribe_model_supports(h->model, TRANSCRIBE_FEATURE_ITN)) {
        rp.itn = digits ? TRANSCRIBE_ITN_MODE_ON : TRANSCRIBE_ITN_MODE_OFF;
    }
    // custom terms, priority order; the library formats them per family and warns where unsupported
    std::vector<std::string> terms;
    std::vector<const char *> term_ptrs;
    if (vocabulary) {
        const jsize nv = env->GetArrayLength(vocabulary);
        for (jsize i = 0; i < nv; i++) {
            auto js = static_cast<jstring>(env->GetObjectArrayElement(vocabulary, i));
            if (!js) continue;
            const char *c = env->GetStringUTFChars(js, nullptr);
            if (c && *c) terms.emplace_back(c);
            if (c) env->ReleaseStringUTFChars(js, c);
            env->DeleteLocalRef(js);
        }
        for (auto &t : terms) term_ptrs.push_back(t.c_str());
        if (!term_ptrs.empty()) {
            rp.vocabulary = term_ptrs.data();
            rp.n_vocabulary = static_cast<int32_t>(term_ptrs.size());
        }
    }

    jfloat *pcm = env->GetFloatArrayElements(audio, nullptr);
    const jsize n = env->GetArrayLength(audio);
    const transcribe_status st = transcribe_run(h->session, pcm, n, &rp);
    env->ReleaseFloatArrayElements(audio, pcm, JNI_ABORT);
    if (lang) env->ReleaseStringUTFChars(language, lang);
    if (target) env->ReleaseStringUTFChars(targetLanguage, target);

    if (st != TRANSCRIBE_OK) {
        last_error = transcribe_status_string(st);
        return nullptr;
    }
    const char *text = transcribe_full_text(h->session);
    return env->NewStringUTF(text ? text : "");
}

// The language the model found in the last transcription on this handle ("ja"), for a model that was
// left to tell it; "" when a language was given, or the family does not say.
JNIEXPORT jstring JNICALL
Java_com_transcribecpp_TranscribeLib_detectedLanguage(JNIEnv *env, jobject, jlong ptr) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    const char *lang = (h && h->session) ? transcribe_detected_language(h->session) : nullptr;
    return env->NewStringUTF(lang ? lang : "");
}

JNIEXPORT void JNICALL
Java_com_transcribecpp_TranscribeLib_free(JNIEnv *, jobject, jlong ptr) {
    auto *h = reinterpret_cast<Handle *>(ptr);
    if (!h) return;
    if (h->session) transcribe_session_free(h->session); // before the model: it only borrows it
    if (h->model) transcribe_model_free(h->model);
    delete h;
}

// ---- Language ID: which language a clip is in, from a LANGID model (VoxLingua107), optionally
// restricted to the languages the speech model knows. Not transcription: it returns a code.

struct LangIdHandle {
    transcribe_model *model = nullptr;
    transcribe_langid_session *session = nullptr;
};

JNIEXPORT jlong JNICALL
Java_com_transcribecpp_LangIdLib_load(JNIEnv *env, jobject, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    transcribe_model *model = nullptr;
    transcribe_status st = transcribe_model_load_file(p, nullptr, &model);
    env->ReleaseStringUTFChars(path, p);
    if (st != TRANSCRIBE_OK || !model) {
        last_error = transcribe_status_string(st);
        return 0;
    }
    transcribe_langid_session *session = nullptr;
    st = transcribe_langid_session_init(model, nullptr, &session);
    if (st != TRANSCRIBE_OK || !session) {
        last_error = transcribe_status_string(st);
        transcribe_model_free(model);
        return 0;
    }
    auto *h = new LangIdHandle();
    h->model = model;
    h->session = session;
    return reinterpret_cast<jlong>(h);
}

JNIEXPORT jstring JNICALL
Java_com_transcribecpp_LangIdLib_lastError(JNIEnv *env, jobject) {
    return env->NewStringUTF(last_error.c_str());
}

// "code;p;allowed_mass" for the most likely language, or null on failure (then lastError()).
JNIEXPORT jstring JNICALL
Java_com_transcribecpp_LangIdLib_detect(JNIEnv *env, jobject, jlong ptr, jfloatArray audio, jobjectArray allowed) {
    auto *h = reinterpret_cast<LangIdHandle *>(ptr);
    std::vector<std::string> codes;
    std::vector<const char *> code_ptrs;
    if (allowed) {
        const jsize n = env->GetArrayLength(allowed);
        for (jsize i = 0; i < n; i++) {
            auto js = static_cast<jstring>(env->GetObjectArrayElement(allowed, i));
            if (!js) continue;
            const char *c = env->GetStringUTFChars(js, nullptr);
            if (c && *c) codes.emplace_back(c);
            if (c) env->ReleaseStringUTFChars(js, c);
            env->DeleteLocalRef(js);
        }
        for (auto &c : codes) code_ptrs.push_back(c.c_str());
    }
    transcribe_langid_params lp;
    transcribe_langid_params_init(&lp);
    if (!code_ptrs.empty()) {
        lp.allowed = code_ptrs.data();
        lp.n_allowed = static_cast<int32_t>(code_ptrs.size());
    }
    jfloat *pcm = env->GetFloatArrayElements(audio, nullptr);
    const jsize n = env->GetArrayLength(audio);
    transcribe_status st = transcribe_langid_run(h->session, pcm, n, &lp);
    env->ReleaseFloatArrayElements(audio, pcm, JNI_ABORT);
    if (st != TRANSCRIBE_OK) {
        last_error = transcribe_status_string(st);
        return nullptr;
    }
    transcribe_langid_result r;
    transcribe_langid_result_init(&r);
    transcribe_langid_candidate c;
    transcribe_langid_candidate_init(&c);
    if (transcribe_langid_get_result(h->session, &r) != TRANSCRIBE_OK || r.n_candidates < 1 ||
        transcribe_langid_get_candidate(h->session, 0, &c) != TRANSCRIBE_OK || !c.code) {
        last_error = "no language candidate";
        return nullptr;
    }
    const std::string out = std::string(c.code) + ";" + std::to_string(c.p) + ";" + std::to_string(r.allowed_mass);
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT void JNICALL
Java_com_transcribecpp_LangIdLib_free(JNIEnv *, jobject, jlong ptr) {
    auto *h = reinterpret_cast<LangIdHandle *>(ptr);
    if (!h) return;
    if (h->session) transcribe_langid_session_free(h->session);
    if (h->model) transcribe_model_free(h->model);
    delete h;
}

} // extern "C"
