// Thin JNI layer over Kirinki's C ABI (kirinki.h). The handle is an opaque pointer owned by Kotlin;
// calls on one handle are serialized on the Kotlin side, as the ABI asks.
#include <jni.h>
#include <cstring>
#include <string>

#include "kirinki.h"

extern "C" {

// Opens a .kbin for the Global model. threads 0 lets the runtime pick the performance cores.
JNIEXPORT jlong JNICALL
Java_com_kirinki_KirinkiLib_load(JNIEnv *env, jobject, jstring path, jint threads) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    kirinki_config_t cfg = kirinki_config_default();
    cfg.num_threads = threads;
    cfg.profile = KIRINKI_PROFILE_MAIN_APP_15S; // our pieces are a few seconds; longer audio is windowed inside
    cfg.use_mmap = 1u;
    cfg.big_core_affinity = 1u;
    cfg.load_edit_model = 0u;  // Global has none
    cfg.apply_itn = 0u;        // numbers as figures are the app's own step, the same for every engine
    kirinki_global_t *h = nullptr;
    kirinki_status_t st = kirinki_global_open(p, &cfg, &h);
    env->ReleaseStringUTFChars(path, p);
    return st == KIRINKI_OK ? reinterpret_cast<jlong>(h) : 0;
}

JNIEXPORT jstring JNICALL
Java_com_kirinki_KirinkiLib_lastError(JNIEnv *env, jobject) {
    const char *e = kirinki_last_error();
    return env->NewStringUTF(e ? e : "");
}

JNIEXPORT void JNICALL
Java_com_kirinki_KirinkiLib_free(JNIEnv *, jobject, jlong h) {
    if (h) kirinki_global_destroy(reinterpret_cast<kirinki_global_t *>(h));
}

// Transcribes 16 kHz mono floats. language is a code such as "pt" or "auto"; verbatim keeps fillers.
// Returns [text, language-the-model-settled-on or ""] or null on failure (then lastError).
JNIEXPORT jobjectArray JNICALL
Java_com_kirinki_KirinkiLib_transcribe(JNIEnv *env, jobject, jlong hp, jfloatArray audio, jstring language, jboolean verbatim) {
    auto *h = reinterpret_cast<kirinki_global_t *>(hp);
    if (!h) return nullptr;
    kirinki_global_options_t opt = kirinki_global_options_default();
    const char *lang = language ? env->GetStringUTFChars(language, nullptr) : nullptr;
    if (lang && *lang && std::strcmp(lang, "auto") != 0) {
        kirinki_language_t l = kirinki_language_from_code(lang);
        opt.language = (l == KIRINKI_LANG_INVALID) ? KIRINKI_LANG_AUTO : l;
    } else {
        opt.language = KIRINKI_LANG_AUTO;
    }
    if (lang) env->ReleaseStringUTFChars(language, lang);
    opt.mode = verbatim ? KIRINKI_MODE_VERBATIM : KIRINKI_MODE_CLEAN;
    jfloat *samples = env->GetFloatArrayElements(audio, nullptr);
    const jsize n = env->GetArrayLength(audio);
    kirinki_result_t res;
    std::memset(&res, 0, sizeof(res));
    kirinki_status_t st = kirinki_global_transcribe_f32(h, samples, static_cast<size_t>(n), &opt, &res);
    env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    if (st != KIRINKI_OK) { kirinki_result_free(&res); return nullptr; }
    std::string text = res.text ? res.text : "";
    std::string code;
    if (res.language != KIRINKI_LANG_AUTO && res.language != KIRINKI_LANG_INVALID) {
        const char *c = kirinki_language_code(res.language);
        if (c) code = c;
    }
    kirinki_result_free(&res);
    jobjectArray out = env->NewObjectArray(2, env->FindClass("java/lang/String"), nullptr);
    env->SetObjectArrayElement(out, 0, env->NewStringUTF(text.c_str()));
    env->SetObjectArrayElement(out, 1, env->NewStringUTF(code.c_str()));
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_kirinki_KirinkiLib_version(JNIEnv *env, jobject) {
    const char *v = kirinki_version();
    return env->NewStringUTF(v ? v : "");
}

} // extern "C"
