package kaizo.co.WhisperVoiceKeyboard.ui.interp

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.SpokenText
import kaizo.co.WhisperVoiceKeyboard.audio.Chunker
import kaizo.co.WhisperVoiceKeyboard.audio.trimSilence
import kaizo.co.WhisperVoiceKeyboard.engine.Engines
import kaizo.co.WhisperVoiceKeyboard.joinPieces
import kaizo.co.WhisperVoiceKeyboard.media.decodeWaveFile
import kaizo.co.WhisperVoiceKeyboard.models.ACTIVE_MODEL_KEY
import kaizo.co.WhisperVoiceKeyboard.models.InterpreterTier
import kaizo.co.WhisperVoiceKeyboard.models.LANGUAGE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.TIERS
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATOR_KEY
import kaizo.co.WhisperVoiceKeyboard.models.catalogById
import kaizo.co.WhisperVoiceKeyboard.models.parts
import kaizo.co.WhisperVoiceKeyboard.models.tierFor
import kaizo.co.WhisperVoiceKeyboard.models.languageName
import kaizo.co.WhisperVoiceKeyboard.recorder.Recorder
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import kaizo.co.WhisperVoiceKeyboard.translate.Translator
import kaizo.co.WhisperVoiceKeyboard.tune.Threads
import kaizo.co.WhisperVoiceKeyboard.ui.main.VOCABULARY_KEY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Collections
import java.util.Locale

private const val TAG = "Interpreter"
private const val TIMEOUT_MS = 90_000L
private const val LOCK_SAMPLES = 16000 * 3 / 2 // 1.5 s of speech before the model's own reading of the language is kept

/**
 * One conversation through the Interpreter screen: the models of the set in use (shared with the
 * keyboard through [Engines]), the microphone, and the latest turn: what was heard, in which
 * language, and what it became in the other one. Face to face is the same session with two
 * microphones, one per side of the table, each saying which language to expect.
 */
class InterpreterSession(app: Application) : AndroidViewModel(app) {
    enum class Side { ME, THEM }

    /** One thing said: as heard, the language it was in, and the translation once it has landed. */
    data class Turn(val heard: String, val heardLang: String?, val translation: String?, val target: String?, val id: Int)

    private val prefs = app.getSharedPreferences(app.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    /** The pair in use, re-read whenever the set changes. */
    var pair by mutableStateOf(Engines.pair(prefs)); private set
    /** The language the phone's owner speaks: "I speak" when it is a side of the pair, else the first side. */
    val mySide: String get() = pair?.let { p -> prefs.getString(LANGUAGE_KEY, p.a)?.takeIf { it == p.a || it == p.b } ?: p.a } ?: "en"
    val theirSide: String get() = pair?.let { if (mySide == it.a) it.b else it.a } ?: "ja"

    var ready by mutableStateOf(false); private set
    var status by mutableStateOf<String?>(null); private set
    /** Why the Interpreter cannot run (no set chosen, a model missing), or null. */
    var problem by mutableStateOf<String?>(null); private set
    var listening by mutableStateOf(false); private set
    var activeSide by mutableStateOf<Side?>(null); private set
    var level by mutableStateOf(0f); private set
    var turn by mutableStateOf<Turn?>(null); private set
    var faceToFace by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null); private set
    /** Hearing the last piece, or translating: the microphone waits. */
    var busy by mutableStateOf(false); private set

    private val recorder = Recorder()
    private var chunker: Chunker? = null
    private val pieces: MutableList<Deferred<String?>> = Collections.synchronizedList(mutableListOf())
    private var detected: String? = null
    private var expected: String? = null
    private var heardSpeech = false
    private var turnCount = 0
    private val recordLock = Mutex()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        Engines.interpreterOpen = true
        load()
    }

    /** Loads the set's models if the keyboard has not; the screen shows the reason when it cannot. */
    fun load() {
        viewModelScope.launch(Dispatchers.IO) {
            problem = null
            ready = false
            pair = Engines.pair(prefs)
            val why = Engines.loadSet(getApplication(), prefs) { status = it }
            status = null
            problem = why
            ready = why == null
        }
    }

    fun clearNotice() { notice = null }

    fun say(text: String) { notice = text }

    /** The sets whose two models are both installed, for the chooser on the title. */
    fun installedSets(): List<InterpreterTier> {
        val files = ModelStore(getApplication()).listAll().map { it.fileName }.toSet() // speech models and translators both
        return TIERS.filter { t -> t.parts.all { it.file in files } }
    }

    /** The set the current choices amount to, if they amount to one. */
    fun currentSet(): InterpreterTier? {
        val store = ModelStore(getApplication())
        return tierFor(store.active(prefs)?.fileName, store.translator(prefs)?.fileName, prefs.getString(TRANSLATE_KEY, ""))
    }

    /** Switches to [tier]: the same three settings the keyboard's Settings page writes, then the models follow. */
    fun useSet(tier: InterpreterTier) {
        val list = ModelStore(getApplication()).listAll()
        val ears = list.firstOrNull { it.fileName == catalogById(tier.hearing).file } ?: return
        val words = list.firstOrNull { it.fileName == catalogById(tier.translator).file } ?: return
        prefs.edit().putString(ACTIVE_MODEL_KEY, ears.id).putString(TRANSLATOR_KEY, words.id).putString(TRANSLATE_KEY, tier.pair).apply()
        turn = null
        detected = null
        load()
    }

    fun noMic() { notice = getApplication<Application>().getString(R.string.interp_mic_needed) }

    /** Starts listening on [side], or stops and works out what was said. */
    fun toggle(side: Side = Side.ME) {
        viewModelScope.launch(Dispatchers.IO) {
            recordLock.withLock { if (listening) stop() else start(side) }
        }
    }

    private suspend fun start(side: Side) {
        if (!ready || busy) return
        val app = getApplication<Application>()
        detected = null
        heardSpeech = false
        level = 0f
        // face to face: each microphone says whose turn it is, so the model is told what to expect
        expected = if (faceToFace) (if (side == Side.ME) mySide else theirSide) else null
        val file = withContext(Dispatchers.IO) { File.createTempFile("interpreter", ".wav", app.cacheDir) }
        val c = Chunker { piece -> transcribePiece(piece) }
        chunker = c
        try {
            recorder.startRecording(
                file,
                onError = { e -> viewModelScope.launch { Log.w(TAG, e); notice = app.getString(R.string.notice_mic_unavailable); listening = false } },
                onLevel = { level = it },
                onAudio = { buf, n -> c.add(buf, n) },
                onSilenced = { notice = app.getString(R.string.notice_mic_in_use) },
            )
        } catch (e: Exception) {
            Log.w(TAG, e)
            notice = app.getString(R.string.notice_mic_unavailable)
            chunker = null
            return
        }
        activeSide = side
        listening = true
    }

    // a piece of a running recording: heard now, joined with the rest when the recording stops
    private fun transcribePiece(samples: FloatArray) {
        pieces += viewModelScope.async(Dispatchers.IO) {
            val speech = trimSilence(samples) ?: return@async null
            heardSpeech = true
            try { recognize(speech) } catch (e: Exception) { Log.w(TAG, e); null }
        }
    }

    private suspend fun recognize(samples: FloatArray): String? {
        val app = getApplication<Application>()
        val engine = Engines.speech ?: return null
        val threads = Threads.effective(prefs, app.getString(R.string.num_threads), Runtime.getRuntime().availableProcessors(), Engines.speechModel?.id)
        val lang = expected ?: detected ?: "auto"
        val heard = Engines.speechLock.withLock { engine.hear(samples, threads, lang, null, vocabulary(), digits()) }
        // a model that says what language it heard settles it for the rest of the recording
        if (lang == "auto" && detected == null && samples.size >= LOCK_SAMPLES) {
            val p = pair
            heard.language?.takeIf { p == null || it == p.a || it == p.b }?.let { detected = it }
        }
        return heard.text.trim()
            .replace(Regex("""\[[-_a-zA-Z0-9 ]*]"""), "")
            .replace(Regex("""\*[-_a-zA-Z0-9 ]*\*"""), "")
            .replace(Regex("""\([-_a-zA-Z0-9 ]*\)"""), "")
            .trim().takeIf { it.isNotEmpty() }
    }

    private suspend fun stop() {
        val app = getApplication<Application>()
        listening = false
        busy = true
        status = app.getString(R.string.interp_hearing)
        try {
            recorder.stopRecording()
            val tail = chunker?.flush()
            chunker = null
            val earlier = synchronized(pieces) { pieces.toList().also { pieces.clear() } }
            val parts = mutableListOf<String>()
            for (d in earlier) withTimeoutOrNull(TIMEOUT_MS) { d.await() }?.let { parts += it }
            tail?.let { trimSilence(it) }?.let { t ->
                heardSpeech = true
                withTimeoutOrNull(TIMEOUT_MS) { recognize(t) }?.let { parts += it }
            }
            if (parts.isEmpty()) {
                notice = app.getString(if (heardSpeech) R.string.notice_nothing_recognized else R.string.notice_nothing_heard)
                return
            }
            finishTurn(joinPieces(parts))
        } catch (e: Exception) {
            Log.w(TAG, e)
            notice = app.getString(R.string.notice_failed)
        } finally {
            busy = false
            status = null
            activeSide = null
            level = 0f
        }
    }

    // What was heard goes on screen at once; the translation follows and replaces the waiting mark.
    private suspend fun finishTurn(heard: String) {
        val app = getApplication<Application>()
        val p = pair ?: return
        val spoken = detected ?: p.spokenSideOf(heard) ?: expected
        val target = p.targetFor(spoken, heard)
        val id = ++turnCount
        turn = Turn(heard, spoken, null, target, id)
        if (target == null) {
            notice = app.getString(R.string.notice_translation_failed)
            return
        }
        val llm = Engines.translator
        if (llm == null) {
            notice = app.getString(R.string.notice_translation_failed)
            return
        }
        status = app.getString(R.string.translating)
        // spoken marks ("question mark") are applied in the language spoken, so they are not translated as words
        val source = SpokenText.punctuation(heard, capitalize = true, lang = spoken ?: "en").text
        val t0 = SystemClock.elapsedRealtime()
        val reply = try {
            withTimeoutOrNull(TIMEOUT_MS) { Translator.translate(llm, Engines.translatorModel?.arch, spoken, target, source) }
        } catch (e: Exception) {
            Log.w(TAG, e)
            null
        }
        if (reply.isNullOrEmpty()) {
            notice = app.getString(R.string.notice_translation_failed)
            return
        }
        Log.i(TAG, "translated [${spoken ?: "?"} -> $target] in ${SystemClock.elapsedRealtime() - t0} ms")
        turn = Turn(source, spoken, reply, target, id)
        // across a table the translation is read out for the other person without a tap
        if (faceToFace) speak(reply, target)
    }

    fun scrap() {
        turn = null
        detected = null
    }

    /** The heard words corrected by hand: translated again as they now stand. */
    fun retranslate(edited: String) {
        val text = edited.trim()
        if (text.isEmpty()) { scrap(); return }
        viewModelScope.launch(Dispatchers.IO) {
            if (busy) return@launch
            busy = true
            try { finishTurn(text) } finally { busy = false; status = null }
        }
    }

    /** Reads [text] aloud in [lang] with the phone's own voice, if one for that language is installed. */
    fun speak(text: String, lang: String) {
        val app = getApplication<Application>()
        if (tts == null) {
            tts = TextToSpeech(app) { result ->
                ttsReady = result == TextToSpeech.SUCCESS
                if (ttsReady) sayNow(text, lang) else notice = app.getString(R.string.interp_no_voice, languageName(lang))
            }
            return
        }
        sayNow(text, lang)
    }

    private fun sayNow(text: String, lang: String) {
        val app = getApplication<Application>()
        val engine = tts ?: return
        if (!ttsReady) return
        val r = engine.setLanguage(Locale.forLanguageTag(lang))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            notice = app.getString(R.string.interp_no_voice, languageName(lang))
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "turn")
    }

    /** Debug builds only: a WAV file in place of the microphone, so the whole path can be tested from a shell. */
    fun feedWav(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            while (!ready && problem == null) delay(100)
            if (!ready) return@launch
            busy = true
            status = getApplication<Application>().getString(R.string.interp_hearing)
            try {
                detected = null
                expected = null
                val samples = decodeWaveFile(File(path))
                val t0 = SystemClock.elapsedRealtime()
                val heard = recognize(samples)
                Log.i(TAG, "wav ${samples.size / 16} ms heard in ${SystemClock.elapsedRealtime() - t0} ms: ${heard ?: "(nothing)"}")
                if (heard == null) { notice = getApplication<Application>().getString(R.string.notice_nothing_heard); return@launch }
                finishTurn(heard)
                Log.i(TAG, "wav turn: ${turn?.translation}")
            } catch (e: Exception) {
                Log.w(TAG, e)
            } finally {
                busy = false
                status = null
            }
        }
    }

    private fun vocabulary(): List<String> =
        prefs.getString(VOCABULARY_KEY, null)?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun digits(): Boolean = prefs.getBoolean(getApplication<Application>().getString(R.string.digits), true)

    override fun onCleared() {
        Engines.interpreterOpen = false
        tts?.shutdown()
        tts = null
        if (listening) CoroutineScope(Dispatchers.IO).launch { try { recorder.stopRecording() } catch (e: Exception) { Log.w(TAG, e) } }
        super.onCleared()
    }
}
