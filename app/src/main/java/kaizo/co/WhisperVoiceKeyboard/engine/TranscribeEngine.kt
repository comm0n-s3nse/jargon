package kaizo.co.WhisperVoiceKeyboard.engine

import com.transcribecpp.TranscribeContext

/**
 * transcribe.cpp: the third engine, for the model families it brings (Canary, which can translate
 * speech; Cohere Transcribe, which hears 14 languages and tells them apart; and others). Models that
 * cannot detect the spoken language are told English when the setting says "auto", rather than failing.
 */
class TranscribeEngine(private val context: TranscribeContext) : SpeechEngine {
    override val canTranslate get() = context.capabilities.canTranslate
    override val canDetectLanguage get() = context.capabilities.canDetectLanguage
    override val languages get() = context.capabilities.languages

    override suspend fun transcribe(
        samples: FloatArray, threads: Int, language: String, translateTo: String?, vocabulary: List<String>, digits: Boolean,
    ): String = hear(samples, threads, language, translateTo, vocabulary, digits).text

    override suspend fun hear(
        samples: FloatArray, threads: Int, language: String, translateTo: String?, vocabulary: List<String>, digits: Boolean,
    ): Hearing {
        val caps = context.capabilities
        // Since 0.6.0 a language the model does not list is an error, not a warning: a hint left over
        // from another model ("ja" for Canary 180M) is dropped, for the model's own detection or English.
        val known = caps.languages
        val fits = { code: String -> known.isEmpty() || code in known }
        val spoken = when {
            language == "auto" && !caps.canDetectLanguage -> if (fits("en")) "en" else known.first()
            language != "auto" && !fits(language) -> if (caps.canDetectLanguage) "auto" else if (fits("en")) "en" else known.first()
            else -> language
        }
        // translating into the language already spoken is just transcription; into one it lacks, too
        val target = translateTo?.takeIf { caps.canTranslate && it.isNotEmpty() && it != spoken && fits(it) }
        val heard = context.hear(samples, threads, spoken, target, vocabulary, digits)
        // the language is the model's own finding only when it was left to find it
        return Hearing(heard.text, heard.language?.takeIf { spoken == "auto" })
    }

    override suspend fun release() = context.release()
}
