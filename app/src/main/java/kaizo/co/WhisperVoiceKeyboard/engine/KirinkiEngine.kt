package kaizo.co.WhisperVoiceKeyboard.engine

import com.kirinki.KirinkiContext

/**
 * Kirinki (Feanor Labs): .kbin models such as Kirinki-Global, Cohere Transcribe 2.0 Nano distilled
 * into 139 MB. It hears 12 languages and tells them apart itself; fillers are kept (its verbatim mode),
 * as the other engines keep them. It takes no vocabulary.
 */
class KirinkiEngine(private val context: KirinkiContext, private val known: List<String>) : SpeechEngine {
    override suspend fun transcribe(
        samples: FloatArray, threads: Int, language: String, translateTo: String?, vocabulary: List<String>, digits: Boolean,
    ) = hear(samples, threads, language, translateTo, vocabulary, digits).text

    override suspend fun hear(
        samples: FloatArray, threads: Int, language: String, translateTo: String?, vocabulary: List<String>, digits: Boolean,
    ): Hearing {
        // a language it does not know is dropped for its own detection rather than refused
        val lang = if (language == "auto" || known.isEmpty() || language in known) language else "auto"
        val h = context.hear(samples, lang, verbatim = true)
        return Hearing(h.text, h.language.takeIf { lang == "auto" && it.isNotEmpty() })
    }

    override val languages: List<String> get() = known

    override suspend fun release() = context.release()
}
