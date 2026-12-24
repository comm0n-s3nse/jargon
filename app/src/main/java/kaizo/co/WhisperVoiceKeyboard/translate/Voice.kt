package kaizo.co.WhisperVoiceKeyboard.translate

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * The phone's own voice, through Android's text-to-speech: one engine for the whole process, used by
 * the keyboard's readback and the Interpreter alike. Jargon ships no voice; whichever engine the
 * phone has speaks, in whichever of its languages are installed.
 */
object Voice {
    private var tts: TextToSpeech? = null
    private var ready = false

    /** Says [text] in [lang]; [onMissing] is called with the language when the phone has no voice for it. */
    @Synchronized
    fun speak(context: Context, text: String, lang: String, onMissing: (String) -> Unit) {
        val engine = tts
        if (engine == null) {
            tts = TextToSpeech(context.applicationContext) { result ->
                ready = result == TextToSpeech.SUCCESS
                if (ready) say(text, lang, onMissing) else onMissing(lang)
            }
            return
        }
        if (ready) say(text, lang, onMissing)
    }

    private fun say(text: String, lang: String, onMissing: (String) -> Unit) {
        val engine = tts ?: return
        val r = engine.setLanguage(Locale.forLanguageTag(lang))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            onMissing(lang)
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jargon")
    }
}
