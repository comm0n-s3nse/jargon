package kaizo.co.WhisperVoiceKeyboard.translate

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * The phone's own voice, through Android's text-to-speech: one engine for the whole process, used by
 * the keyboard's readback and the Interpreter alike. Jargon ships no voice; whichever engine the
 * phone has speaks, in whichever of its languages are installed. [speaking] is true while it talks,
 * so a speaker button can turn into a stop button.
 */
object Voice {
    private var tts: TextToSpeech? = null
    private var ready = false
    var speaking by mutableStateOf(false)
        private set

    /** Says [text] in [lang]; [onMissing] is called with the language when the phone has no voice for it. */
    @Synchronized
    fun speak(context: Context, text: String, lang: String, onMissing: (String) -> Unit) {
        val engine = tts
        if (engine == null) {
            tts = TextToSpeech(context.applicationContext) { result ->
                ready = result == TextToSpeech.SUCCESS
                if (ready) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) { speaking = true }
                        override fun onDone(utteranceId: String?) { speaking = false }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { speaking = false }
                        override fun onError(utteranceId: String?, errorCode: Int) { speaking = false }
                        override fun onStop(utteranceId: String?, interrupted: Boolean) { speaking = false }
                    })
                    say(text, lang, onMissing)
                } else onMissing(lang)
            }
            return
        }
        if (ready) say(text, lang, onMissing)
    }

    /** Cuts the voice off mid-sentence. */
    fun stop() {
        try { tts?.stop() } catch (_: Exception) {}
        speaking = false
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
