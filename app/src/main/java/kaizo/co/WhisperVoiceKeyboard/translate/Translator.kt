package kaizo.co.WhisperVoiceKeyboard.translate

import com.llamacpp.LlmContext
import kaizo.co.WhisperVoiceKeyboard.isCjkText
import java.util.Locale

/**
 * The "Write in" setting: off, one language the text always comes out in, or a pair of languages
 * where whichever one is heard is written as the other, so two people can talk through the keyboard.
 */
sealed class TranslateSetting {
    object Off : TranslateSetting()

    data class Into(val code: String) : TranslateSetting()

    data class Between(val a: String, val b: String) : TranslateSetting() {
        val code get() = "pair:$a:$b"

        /**
         * The language to write: the other side of what was spoken ([spoken], from the detector or the
         * setting) or, when that is unknown, from the script of [text]: Japanese or Chinese characters
         * mean that side was heard, anything else means the other side was.
         */
        fun targetFor(spoken: String?, text: String): String? {
            if (spoken == a) return b
            if (spoken == b) return a
            return spokenSideOf(text)?.let { if (it == a) b else a }
        }

        /**
         * The side of the pair [text] is in, read from its script: Japanese or Chinese characters
         * mean the one side of a pair that has one, anything else the other. For two Latin-script
         * languages the small words and accented letters decide ([LanguageGuess]); null when they do
         * not, which a detector or the side expected then has to settle.
         */
        fun spokenSideOf(text: String): String? {
            val cjkSide = listOf(a, b).singleOrNull { it in CJK_LANGS }
                ?: return LanguageGuess.guess(text, listOf(a, b)) // two Latin-script languages: the words decide
            val otherSide = if (cjkSide == a) b else a
            return if (isCjkText(text)) cjkSide else otherSide
        }
    }

    companion object {
        private val CJK_LANGS = setOf("ja", "zh", "yue", "ko")

        fun parse(raw: String?): TranslateSetting {
            val s = raw.orEmpty()
            if (s.isEmpty()) return Off
            if (s.startsWith("pair:")) {
                val parts = s.split(':')
                return if (parts.size == 3 && parts[1].isNotEmpty() && parts[2].isNotEmpty()) Between(parts[1], parts[2]) else Off
            }
            return Into(s)
        }
    }
}

/** The one job the language model does here: turn a sentence into another language, and nothing else. */
object Translator {
    const val MAX_TOKENS = 256

    /**
     * How a model is asked. CHAT: a system instruction and a user message in the model's chat
     * template (Qwen and the like). PLAMO: Preferred Networks' translation models read their own
     * tagged format, which llama.cpp's template function does not know, so the prompt is written here.
     */
    enum class Family { CHAT, PLAMO, HYMT }

    /** The prompt family for a GGUF's general.architecture. */
    fun family(arch: String?): Family = when (arch) {
        "plamo3", "plamo2" -> Family.PLAMO
        "hunyuan-dense", "hunyuan_v1_dense" -> Family.HYMT
        else -> Family.CHAT
    }

    /**
     * Hy-MT3's prompt (Tencent's translation models): one user turn with the instruction its card
     * gives, no system prompt; the GGUF does not add the start token, so it is written here. The
     * model ends its answer with its end token, which stops generation. Ran this way in the bake-offs
     * of 2026-12-22 and 2026-12-26.
     */
    fun hymtPrompt(target: String, text: String): String =
        "<\uFF5Chy_begin\u2581of\u2581sentence\uFF5C><\uFF5Chy_User\uFF5C>Translate the following text into ${languageName(target)}. " +
            "Note that you should only output the translated result without any additional explanation:\n\n$text<\uFF5Chy_Assistant\uFF5C>"

    /**
     * PLaMo Translate's prompt: a translation record with the input in [source] and the output asked
     * in [target], the polite form for Japanese (the register for talking with strangers). The model
     * answers with the translation and closes it with its tag token, which ends generation.
     */
    fun plamoPrompt(source: String, target: String, text: String, polite: Boolean = true): String {
        val form = if (polite && target == "ja") "<|plamo:key|>form<|plamo:val|>polite" else ""
        return "<|plamo:tag|>dataset<|plamo:msg|>translation" +
            "<|plamo:tag|>input<|plamo:key|>lang<|plamo:val|>${languageName(source)}<|plamo:msg|>$text" +
            "<|plamo:tag|>output<|plamo:key|>lang<|plamo:val|>${languageName(target)}$form<|plamo:msg|>"
    }

    /**
     * [text] translated into [target] by [llm], a model of architecture [arch]. [source] is the language
     * spoken when known; otherwise Japanese or Chinese characters mean that side of the pair, and
     * anything else means English. The reply comes back cleaned, empty when the model gave nothing.
     */
    suspend fun translate(llm: LlmContext, arch: String?, source: String?, target: String, text: String): String {
        val reply = when (family(arch)) {
            Family.PLAMO -> {
                val src = source ?: if (isCjkText(text)) (if (target == "ja") "zh" else "ja") else "en"
                llm.completeRaw(plamoPrompt(src, target, text), MAX_TOKENS)
            }
            Family.HYMT -> llm.completeRaw(hymtPrompt(target, text), MAX_TOKENS)
            Family.CHAT -> llm.complete(systemPrompt(target), text, MAX_TOKENS)
        }
        return clean(reply)
    }

    private val NAMES = mapOf(
        "en" to "English", "ja" to "Japanese", "pt" to "Portuguese", "es" to "Spanish", "fr" to "French",
        "de" to "German", "it" to "Italian", "nl" to "Dutch", "pl" to "Polish", "sv" to "Swedish",
        "tr" to "Turkish", "ru" to "Russian", "uk" to "Ukrainian", "ko" to "Korean", "zh" to "Chinese",
        "yue" to "Cantonese", "ar" to "Arabic", "hi" to "Hindi", "sl" to "Slovenian",
    )

    /** The language's English name, which is what the model understands best in an instruction. */
    fun languageName(code: String): String =
        NAMES[code] ?: Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotEmpty() && it != code } ?: code

    fun systemPrompt(target: String): String =
        "You are an interpreter for a traveller. Translate the user's message into ${languageName(target)}. " +
            "Keep the names of places and people, numbers, times, prices and the names of foods exact. " +
            "Write it the way a native speaker would say it. " +
            "Reply with the translation only: no explanation, no quotation marks, no alternatives."

    /** The model's reply stripped of what is not the translation: thinking, a label, quotes, commentary. */
    fun clean(reply: String): String {
        var s = reply.replace(Regex("""(?s)<think>.*?</think>"""), "").replace(Regex("""<\|plamo:[a-z]+\|>.*"""), "")
            .replace(Regex("""<\uFF5Chy_[^\uFF5C]*\uFF5C>.*"""), "").trim()
        s = s.replace(Regex("""^(Translation|翻訳)\s*[:：]\s*""", RegexOption.IGNORE_CASE), "")
        // only the first paragraph: anything after a blank line is commentary
        s = s.split(Regex("""\n\s*\n"""))[0].trim()
        val quoted = s.length >= 2 && (
            (s.first() == '"' && s.last() == '"') || (s.first() == '“' && s.last() == '”') ||
                (s.first() == '「' && s.last() == '」')
            )
        if (quoted) s = s.substring(1, s.length - 1).trim()
        return s
    }
}
