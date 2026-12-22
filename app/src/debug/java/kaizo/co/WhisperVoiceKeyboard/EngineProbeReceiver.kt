package kaizo.co.WhisperVoiceKeyboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.llamacpp.LlmContext
import com.parakeetcpp.ParakeetContext
import com.transcribecpp.TranscribeContext
import com.whispercpp.whisper.WhisperContext
import kaizo.co.WhisperVoiceKeyboard.engine.ParakeetEngine
import kaizo.co.WhisperVoiceKeyboard.engine.SpeechEngine
import kaizo.co.WhisperVoiceKeyboard.engine.TranscribeEngine
import kaizo.co.WhisperVoiceKeyboard.engine.WhisperEngine
import kaizo.co.WhisperVoiceKeyboard.media.decodeWaveFile
import kaizo.co.WhisperVoiceKeyboard.models.Gguf
import kaizo.co.WhisperVoiceKeyboard.models.ModelEngine
import kaizo.co.WhisperVoiceKeyboard.models.engineFor
import kaizo.co.WhisperVoiceKeyboard.translate.Translator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "PROBE"

/**
 * Debug-only. For each model path in --es models a,b: picks its engine the way the app does (from
 * the file's header), loads it, and times --ei runs transcriptions of --es wav at --ei threads,
 * optionally with --es language xx and --es translate yy. A text language model among the paths is
 * loaded as the translator: it translates --es text, if given, and each transcript, into the
 * --es translate language. Results go to logcat under PROBE.
 * The app must be in the foreground, or Android freezes it as idle part-way through.
 */
class EngineProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val paths = intent.getStringExtra("models")?.split(",") ?: return
        val wav = intent.getStringExtra("wav")
        val threads = intent.getIntExtra("threads", 4)
        val runs = intent.getIntExtra("runs", 3)
        val language = intent.getStringExtra("language") ?: "en"
        val translate = intent.getStringExtra("translate")
        val text = intent.getStringExtra("text")
        CoroutineScope(Dispatchers.Default).launch {
            val loaded = mutableListOf<Pair<String, SpeechEngine>>()
            var llm: LlmContext? = null
            var llmArch: String? = null
            try {
                for (path in paths) {
                    val file = File(path)
                    val info = Gguf.read(file)
                    val engine = engineFor(file.name, info)
                        ?: throw IllegalStateException("${file.name}: no engine for this file")
                    val t0 = SystemClock.elapsedRealtime()
                    if (engine == ModelEngine.LLAMA_CPP) {
                        llm = LlmContext.load(path, threads)
                        llmArch = info?.architecture
                        Log.i(TAG, "${file.name}: engine=$engine (translator), loaded in ${SystemClock.elapsedRealtime() - t0} ms")
                        continue
                    }
                    val speech: SpeechEngine = when (engine) {
                        ModelEngine.WHISPER_CPP -> WhisperEngine(WhisperContext.createContextFromFile(path))
                        ModelEngine.PARAKEET_CPP -> ParakeetEngine(ParakeetContext.load(path))
                        ModelEngine.TRANSCRIBE_CPP -> TranscribeEngine(TranscribeContext.load(path, threads))
                        ModelEngine.LLAMA_CPP -> throw IllegalStateException("handled above")
                    }
                    loaded += file.name to speech
                    Log.i(TAG, "${file.name}: engine=$engine, loaded in ${SystemClock.elapsedRealtime() - t0} ms, canTranslate=${speech.canTranslate}")
                }
                val transcripts = mutableListOf<String>()
                if (wav != null && loaded.isNotEmpty()) {
                    val samples = decodeWaveFile(File(wav))
                    Log.i(TAG, "audio ${samples.size / 16} ms, $threads threads, language=$language, translate=$translate")
                    for ((name, speech) in loaded) {
                        // the speech model translates itself only when there is no translator to do it
                        val own = translate?.takeIf { llm == null }
                        repeat(runs) { i ->
                            val t0 = SystemClock.elapsedRealtime()
                            val out = speech.transcribe(samples, threads, language, own)
                            Log.i(TAG, "$name run ${i + 1}: ${SystemClock.elapsedRealtime() - t0} ms: ${out.trim()}")
                            if (i == runs - 1) transcripts += out.trim()
                        }
                    }
                }
                val translator = llm
                if (translator != null) {
                    val target = translate ?: "ja"
                    for (s in listOfNotNull(text) + transcripts) {
                        repeat(runs) { i ->
                            val t0 = SystemClock.elapsedRealtime()
                            val out = Translator.translate(translator, llmArch, null, target, s)
                            Log.i(TAG, "translate -> $target run ${i + 1}: ${SystemClock.elapsedRealtime() - t0} ms: $s => $out")
                        }
                    }
                }
                val mem = File("/proc/self/status").readLines().filter { it.startsWith("VmHWM") }
                Log.i(TAG, "memory with ${loaded.size} speech model(s)${if (llm != null) " + translator" else ""} loaded: ${mem.joinToString(" ").replace(Regex("\\s+"), " ")}")
            } catch (e: Throwable) {
                Log.e(TAG, "failed", e)
            } finally {
                loaded.forEach { it.second.release() }
                llm?.release()
                Log.i(TAG, "done")
            }
        }
    }
}
