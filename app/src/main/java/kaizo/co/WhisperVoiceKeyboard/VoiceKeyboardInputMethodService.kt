package kaizo.co.WhisperVoiceKeyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import kaizo.co.WhisperVoiceKeyboard.models.languageFor
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.ModelEntry
import kaizo.co.WhisperVoiceKeyboard.models.LANGUAGE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATE_KEY
import kaizo.co.WhisperVoiceKeyboard.ui.main.ENTER_HINT_KEY
import kaizo.co.WhisperVoiceKeyboard.ui.main.VOCABULARY_KEY
import kaizo.co.WhisperVoiceKeyboard.models.RECENT_TRANSLATE_MAX
import kaizo.co.WhisperVoiceKeyboard.models.recentTranslateTargets
import kaizo.co.WhisperVoiceKeyboard.models.rememberTranslateTarget
import kaizo.co.WhisperVoiceKeyboard.models.ACTIVE_MODEL_KEY
import kaizo.co.WhisperVoiceKeyboard.engine.WhisperEngine
import kaizo.co.WhisperVoiceKeyboard.engine.SpeechEngine
import kaizo.co.WhisperVoiceKeyboard.engine.Engines
import kaizo.co.WhisperVoiceKeyboard.models.catalogById
import kaizo.co.WhisperVoiceKeyboard.models.interpreterSet
import kaizo.co.WhisperVoiceKeyboard.models.languageName
import kaizo.co.WhisperVoiceKeyboard.translate.Voice
import kaizo.co.WhisperVoiceKeyboard.models.PAIR_EN_JA
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import kaizo.co.WhisperVoiceKeyboard.translate.Translator
import com.llamacpp.LlmContext
import kotlin.math.sin
import kotlin.math.PI
import kotlinx.coroutines.delay
import kaizo.co.WhisperVoiceKeyboard.tune.pickThreads
import kaizo.co.WhisperVoiceKeyboard.tune.Threads
import android.os.SystemClock
import android.content.Context
import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.whispercpp.whisper.WhisperContext
import kaizo.co.WhisperVoiceKeyboard.audio.trimSilence
import kaizo.co.WhisperVoiceKeyboard.recorder.Recorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kaizo.co.WhisperVoiceKeyboard.audio.Chunker
import com.transcribecpp.Detection
import com.transcribecpp.LangIdContext
import kaizo.co.WhisperVoiceKeyboard.models.hears
import kaizo.co.WhisperVoiceKeyboard.models.hearsAll
import kaizo.co.WhisperVoiceKeyboard.models.secondEarsFor
import kaizo.co.WhisperVoiceKeyboard.models.LANG_ID_FILE
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

private const val LOG_TAG = "VoiceKeyboardInputMethodService"

// how much text either side of the cursor identifies an edit, and how many edits are kept
private const val CONTEXT_CHARS = 12
private const val MAX_EDITS = 8
// a model call that takes longer than this has hung: the engine is dropped and loaded afresh
private const val ENGINE_TIMEOUT_MS = 90_000L
// Auto: how sure the detector must be, and how much speech it must have heard, to lock a recording
private const val DETECT_SURE_P = 0.5f
private const val DETECT_LOCK_SAMPLES = 16000 * 3 / 2 // 1.5 s
// between the two sides of a pair, the detector's pick must have this share of the two; two choices
// are decided sooner than Canary's 25, so a second of speech locks the recording
private const val PAIR_SURE_SHARE = 0.8f
private const val PAIR_LOCK_SAMPLES = 16000 // 1 s

// "Offline agent coming soon!" in the languages the models speak; the fallback is English
private val COMING_SOON = mapOf(
    "en" to "Offline agent coming soon!", "pt" to "Agente offline em breve!", "es" to "¡Agente sin conexión, muy pronto!",
    "fr" to "Agent hors ligne, bientôt !", "de" to "Offline-Agent kommt bald!", "it" to "Agente offline in arrivo!",
    "nl" to "Offline agent komt eraan!", "pl" to "Agent offline już wkrótce!", "sl" to "Agent brez povezave kmalu!", "ja" to "オフラインエージェント、近日公開！",
    "sv" to "Offline-agent kommer snart!", "ru" to "Офлайн-агент скоро!", "uk" to "Офлайн-агент незабаром!",
    "cs" to "Offline agent již brzy!", "da" to "Offline-agent kommer snart!", "fi" to "Offline-agentti tulossa pian!",
    "hu" to "Offline ügynök hamarosan!", "ro" to "Agent offline în curând!", "el" to "Σύντομα πράκτορας εκτός σύνδεσης!",
    "tr" to "Çevrimdışı ajan yakında!", "ja" to "オフラインエージェント、近日公開！", "ko" to "오프라인 에이전트 곧 출시!",
    "zh" to "离线助手即将推出！", "ar" to "الوكيل دون اتصال قريبًا!", "hi" to "ऑफ़लाइन एजेंट जल्द ही!",
)

class VoiceKeyboardInputMethodService : InputMethodService(), LifecycleOwner,
    SavedStateRegistryOwner {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)

    // handle audio manager
    private val audioManager: AudioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS -> {
                Log.w(LOG_TAG, "loss of focus")
                toggleRecord()
            }
        }
    }

    private val focusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        ).setAcceptsDelayedFocusGain(false).setOnAudioFocusChangeListener(focusChangeListener)
            .build()

    override fun onStartInputView(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        synchronized(editLock) {
            edits.clear()
            runEdit = null
        }
        // picks up a model or "Auto" chosen in settings while the service is already running
        drawer = false
        scope.launch { if (!isRecording) prepare() }
    }

    // an edit only stays undoable while the text around the cursor is still what it left,
    // so a manual edit or cursor move drops the stack
    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd
        )
        synchronized(editLock) {
            edits.lastOrNull()?.let { if (!stillApplies(it)) edits.clear() }
        }
        lastSelStart = newSelStart
    }

    // the editor's own word on where the cursor is, from its last selection update
    private var lastSelStart = -1

    /**
     * The text before the cursor. Some editors answer "" to [InputConnection.getTextBeforeCursor] for
     * text they do hold (seen as a capital letter landing mid-sentence after a tap into the text), so
     * an empty answer is checked against the extracted text and the editor's last selection update:
     * null when the editor says nothing but its cursor is not at the start.
     */
    private fun textBeforeCursor(n: Int): String? {
        val ic = currentInputConnection ?: return null
        val direct = ic.getTextBeforeCursor(n, 0)?.toString()
        if (!direct.isNullOrEmpty()) return direct
        val extracted = try {
            ic.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 256 }, 0)
        } catch (e: Exception) {
            null
        }
        val text = extracted?.text?.toString()
        val sel = extracted?.selectionStart ?: -1
        if (text != null && sel > 0) return text.substring(0, minOf(sel, text.length)).takeLast(n)
        if (lastSelStart > 0) {
            Log.d(LOG_TAG, "editor gave no text before a cursor at $lastSelStart; not a sentence start")
            return null
        }
        return direct
    }

    private var keyboardView: VoiceKeyboardView? = null

    /**
     * The window is taller than the strip by its clear headroom (see HEADROOM_MM in the view), so that a
     * finger sliding up off a key keeps reporting its position instead of being clamped at the window's
     * edge. Apps are told the keyboard is only the strip, and only the strip takes taps; a drag that began
     * on a key goes on being delivered to this window wherever it goes.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val v = keyboardView ?: return
        if (v.height == 0) return
        val top = v.headroomPx.coerceAtMost(v.height)
        outInsets.contentTopInsets += top
        outInsets.visibleTopInsets += top
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        outInsets.touchableRegion.set(0, top, v.width, v.height)
    }

    override fun onCreateInputView(): View {
        val view = VoiceKeyboardView(this)
        keyboardView = view
        window!!.window!!.let { w ->
            // The keys float over the app, so the window itself paints nothing. Left to the system theme,
            // some Android builds (a Motorola Android 14, 2026-12-23) fill the keyboard window with a grey
            // that shows as a band around the keys; others leave it clear.
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            w.decorView.setViewTreeLifecycleOwner(this)
            w.decorView.setViewTreeSavedStateRegistryOwner(this)
        }
        return view
    }

    // Lifecycle Methods
    private var lifecycleRegistry: LifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle = lifecycleRegistry

    private fun handleLifecycleEvent(event: Lifecycle.Event) =
        lifecycleRegistry.handleLifecycleEvent(event)

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryCtrl.performRestore(null)
        handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        modelsPath = File(application.filesDir, "models")
        samplesPath = File(application.filesDir, "samples")
        sharedPref = application.getSharedPreferences(
            getString(R.string.preference_file_key), Context.MODE_PRIVATE
        )
        enterHint = sharedPref?.getBoolean(ENTER_HINT_KEY, true) ?: true
        prefListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == ENTER_HINT_KEY) enterHint = p.getBoolean(ENTER_HINT_KEY, true)
        }.also { sharedPref?.registerOnSharedPreferenceChangeListener(it) }

        scope.launch {
            printSystemInfo()
            // the packed model moves to the model folder once (see ModelStore.unpackBundled)
            withContext(Dispatchers.IO) { try { ModelStore(application).unpackBundled() } catch (e: Exception) { } }
            loadData()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // This runs on the main thread, so it must not wait: a transcription pass in progress can
        // hold the engine for seconds, and the system gives the main thread five before it calls
        // the app unresponsive. Detach what needs freeing and let it finish on its own. The models
        // are shared with the Interpreter screen: while one is open they stay for it.
        val leaving = if (Engines.interpreterOpen) null else engine
        if (!Engines.interpreterOpen) {
            val leavingDetector = langId
            langId = null
            val leavingTranslator = translator
            translator = null
            translatorModel = null
            if (leavingTranslator != null) CoroutineScope(Dispatchers.IO).launch { try { leavingTranslator.release() } catch (e: Exception) { Log.w(LOG_TAG, e) } }
            val leavingSecond = secondEngine
            secondEngine = null
            secondModel = null
            if (leavingSecond != null) CoroutineScope(Dispatchers.IO).launch { try { leavingSecond.release() } catch (e: Exception) { Log.w(LOG_TAG, e) } }
            if (leavingDetector != null) scope.launch { try { leavingDetector.release() } catch (e: Exception) { Log.w(LOG_TAG, e) } }
            engine = null
        }
        val wasRecording = isRecording
        job.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            if (wasRecording) recorder.stopRecording()
            leaving?.release()
        }
        handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }

    // SaveStateRegistry Methods
    private val savedStateRegistryCtrl = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry = savedStateRegistryCtrl.savedStateRegistry

    // The loaded models live in [Engines], shared with the Interpreter screen; these properties keep
    // the service's own logic as it was. (Originally from whispercppdemo's MainScreenViewModel.)
    private var engine: SpeechEngine?
        get() = Engines.speech
        set(value) { Engines.speech = value }
    private var loadedModel: ModelEntry?
        get() = Engines.speechModel
        set(value) { Engines.speechModel = value }
    private var recordedFile: File? = null
    // While a recording runs, finished pieces of it are transcribed in the background (see Chunker),
    // so stopping leaves only the last piece to do. One engine call at a time.
    private var engineLock: Mutex // replaced when a call never returns, so the next one is not stuck behind it
        get() = Engines.speechLock
        set(value) { Engines.speechLock = value }
    // the language detector, loaded on first need and kept; and what it heard in this recording
    private var langId: LangIdContext?
        get() = Engines.langId
        set(value) { Engines.langId = value }
    private var detected: String? = null
    // what this recording found: speech in at least one piece; the system muting us for another app
    private var heardSpeech = false
    private var silenced = false
    // The translator, a text language model: loaded while "Write in" asks for a language and one is
    // installed, and let go when translation is off, so its memory is held only while it is wanted.
    private var translator: LlmContext?
        get() = Engines.translator
        set(value) { Engines.translator = value }
    private var translatorModel: ModelEntry?
        get() = Engines.translatorModel
        set(value) { Engines.translatorModel = value }
    private var translatorAvailable = false // one is installed, loaded or not
    // the last translation, large on the strip until tapped or the next dictation
    var bigText by mutableStateOf<String?>(null)
    // For a pair ("English \u21c4 Japanese") with a speech model that hears only one side: a second
    // model for the other side, from what is installed. The detector says which one each piece is for.
    private var secondEngine: SpeechEngine?
        get() = Engines.second
        set(value) { Engines.second = value }
    private var secondModel: ModelEntry?
        get() = Engines.secondModel
        set(value) { Engines.secondModel = value }
    private var secondLock: Mutex
        get() = Engines.secondLock
        set(value) { Engines.secondLock = value }
    private var chunker: Chunker? = null
    private val chunkTexts: MutableList<Deferred<String?>> = Collections.synchronizedList(mutableListOf())
    private var recorder: Recorder = Recorder()
    var canTranscribe by mutableStateOf(false)
        private set
    var isRecording by mutableStateOf(false)
    var micLevel by mutableStateOf(0f) // how loud the mic is right now, 0 to 1, for the level bars
    var enterHint by mutableStateOf(true) // the small gear on the enter key (Appearance)
    var pairSet by mutableStateOf(false) // "Write in" is a language pair: the keyboard is translating what it hears
    var interpreterReady by mutableStateOf(false) // a set is installed: the strip shows the twin-arrow key
    var drawer by mutableStateOf(false) // the key's drawer is open above the strip
    private var bigTextLang: String? = null // the language of [bigText], for reading it aloud
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
        private set
    private var modelsPath: File? = null
    private var samplesPath: File? = null
    private var sharedPref: SharedPreferences? = null
    private val maxThreads = Runtime.getRuntime().availableProcessors()
    // shown on the mic button while the keyboard times itself ("Tuning… 2/6")
    var statusText by mutableStateOf<String?>(null)
        private set
    private var busy = false // loading a model or tuning; the mic waits

    private var leading: String = ""
    private var trailing: String = ""

    // text highlighted when recording started; the dictation replaces it
    private var replaced: String? = null

    // true: next utterance starts a sentence, false: continues one, null: leave the model's case alone
    private var sentenceStart: Boolean? = null

    // Undo stack, newest last: dictations (with the spaces they carry and any highlight they
    // replaced) and runs of deletions. Each edit remembers the text around the cursor as it
    // stood right after it, and only applies while that still holds.
    private class Edit(
        val inserted: String, var deleted: String, var before: String, var after: String
    ) {
        val isDictation get() = inserted.isNotEmpty()
    }

    private val editLock = Any()
    private val edits = ArrayList<Edit>()
    private var runEdit: Edit? = null
    // the dictation the last drag-left took out, for drag-right to put back
    private var redo: Edit? = null

    private fun contextNow(): Pair<String, String> {
        val ic = currentInputConnection
        return Pair(
            ic?.getTextBeforeCursor(CONTEXT_CHARS, 0)?.toString().orEmpty(),
            ic?.getTextAfterCursor(CONTEXT_CHARS, 0)?.toString().orEmpty()
        )
    }

    private fun stillApplies(edit: Edit) = contextNow() == Pair(edit.before, edit.after)

    // nothing typed into a password or email field is kept, not even in memory
    private fun keepsNoHistory(): Boolean {
        val inputType = currentInputEditorInfo?.inputType ?: 0
        return isPasswordField(inputType) || isEmailField(inputType)
    }

    // call once the dictation is in the field
    private fun pushEdit(inserted: String, deleted: String) {
        if (keepsNoHistory()) return
        synchronized(editLock) {
            val (before, after) = contextNow()
            edits.add(Edit(inserted, deleted, before, after))
            if (edits.size > MAX_EDITS) edits.removeAt(0)
        }
    }

    // call at the start of a backspace press: its deletions become one edit
    fun beginDeleteRun() = synchronized(editLock) { runEdit = null }

    private fun recordDeletion(text: String) {
        if (keepsNoHistory()) return
        synchronized(editLock) {
            val (before, after) = contextNow()
            val run = runEdit
            if (run != null && edits.lastOrNull() === run) {
                run.deleted = text + run.deleted
                run.before = before
                run.after = after
            } else {
                val edit = Edit("", text, before, after)
                edits.add(edit)
                runEdit = edit
                if (edits.size > MAX_EDITS) edits.removeAt(0)
            }
        }
    }

    // undoes the newest edit if the field still looks the way it left it
    private fun undoOne(): Boolean = synchronized(editLock) {
        val ic = currentInputConnection ?: return false
        val edit = edits.lastOrNull() ?: return false
        if (!stillApplies(edit)) {
            edits.clear()
            return false
        }
        if (edit.inserted.isNotEmpty()) {
            ic.deleteSurroundingTextInCodePoints(
                edit.inserted.codePointCount(0, edit.inserted.length), 0
            )
        }
        if (edit.deleted.isNotEmpty()) ic.commitText(edit.deleted, 1)
        edits.removeAt(edits.lastIndex)
        true
    }

    // Takes out the last dictation, whatever backspacing happened since: whatever of its text is
    // still in front of the cursor goes, and what it had replaced comes back. Backspace edits in
    // between are dropped; they are not what a drag on the backspace key means.
    private fun undoDictation(): Boolean = synchronized(editLock) {
        val ic = currentInputConnection ?: return false
        val idx = edits.indexOfLast { it.isDictation }
        if (idx < 0) return false
        val edit = edits[idx]
        val before = ic.getTextBeforeCursor(edit.inserted.length + CONTEXT_CHARS, 0)?.toString().orEmpty()
        // the longest start of the dictation that still ends at the cursor
        var keep = minOf(edit.inserted.length, before.length)
        while (keep > 0 && !before.endsWith(edit.inserted.substring(0, keep))) keep--
        val remaining = edit.inserted.substring(0, keep)
        if (remaining.isBlank()) {
            edits.clear()
            return false
        }
        ic.deleteSurroundingTextInCodePoints(remaining.codePointCount(0, remaining.length), 0)
        if (edit.deleted.isNotEmpty()) ic.commitText(edit.deleted, 1)
        while (edits.size > idx) edits.removeAt(edits.lastIndex)
        redo = Edit(remaining, edit.deleted, "", "")
        true
    }

    // Drag-left on backspace. The touch itself deleted a character, so a plain drag takes that
    // back and then undoes the last dictation. If the touch had turned into a hold (repeated),
    // the drag undoes just that held run.
    fun undoAfterBackspaceGesture(repeated: Boolean) {
        synchronized(editLock) {
            val own = runEdit
            if (own != null && edits.lastOrNull() === own) undoOne()
            if (!repeated) undoDictation()
            runEdit = null
        }
    }

    // Drag-right on backspace: the dictation the last drag-left took out comes back, in place of
    // what it had replaced. The touch's own deleted character is restored first.
    fun redoAfterBackspaceGesture() {
        synchronized(editLock) {
            val own = runEdit
            if (own != null && edits.lastOrNull() === own) undoOne()
            runEdit = null
            val ic = currentInputConnection ?: return
            val r = redo ?: return
            redo = null
            if (r.deleted.isNotEmpty()) {
                val before = ic.getTextBeforeCursor(r.deleted.length, 0)?.toString().orEmpty()
                if (before != r.deleted) return
                ic.deleteSurroundingTextInCodePoints(r.deleted.codePointCount(0, r.deleted.length), 0)
            }
            ic.commitText(r.inserted, 1)
            val (before, after) = contextNow()
            edits.add(Edit(r.inserted, r.deleted, before, after))
            if (edits.size > MAX_EDITS) edits.removeAt(0)
        }
    }

    private fun threads(): Int = threadsFor(loadedModel)

    // the tuned count for [model], or the default before it is tuned
    private fun threadsFor(model: ModelEntry?): Int = sharedPref?.let {
        Threads.effective(it, application.getString(R.string.num_threads), maxThreads, model?.id)
    } ?: maxThreads

    // 3 s of speech-like sound; whisper's cost barely depends on the content
    private fun tuningSample(): FloatArray {
        val rng = java.util.Random(7)
        return FloatArray(16000 * 3) { i ->
            val t = i / 16000f
            val syllables = 0.5f + 0.5f * sin(2 * PI * 3 * t).toFloat()
            syllables * (0.15f * sin(2 * PI * 180 * t).toFloat() +
                0.08f * sin(2 * PI * 540 * t).toFloat()) + 0.01f * (rng.nextFloat() - 0.5f)
        }
    }

    // Loads the selected model if it is not the one in memory, then tunes the thread count if
    // that has not been done for it. Cheap when there is nothing to do, so it runs each time
    // the keyboard opens and picks up changes made in settings.
    private suspend fun prepare() = Engines.loadLock.withLock { prepareLocked() }

    private suspend fun prepareLocked() {
        val prefs = sharedPref ?: return
        pairSet = translateSetting() is TranslateSetting.Between
        Log.d(LOG_TAG, "prepare: pair=$pairSet loaded=${loadedModel?.id} translator=${translatorModel?.id} busy=$busy")
        if (busy) return
        val store = ModelStore(application)
        val everything = store.listAll()
        val set = interpreterSet(prefs, everything.map { it.fileName }.toSet())
        interpreterReady = set != null
        // "Write in" on the Interpreter's pair: the keyboard borrows the set's two models for the
        // duration; otherwise it uses the speech model chosen for dictation
        val borrowing = set != null && translateSetting().let { it is TranslateSetting.Between && it.code == set.pair }
        val wanted = (if (borrowing) everything.firstOrNull { it.fileName == catalogById(set!!.hearing).file } else null) ?: store.active(prefs)
        if (wanted == null) {
            // a copy that shipped without a model, before the first download: the key says what to do
            engine?.release()
            engine = null
            loadedModel = null
            canTranscribe = false
            statusText = getString(R.string.no_model_hint)
            return
        }
        if (statusText == getString(R.string.no_model_hint)) statusText = null
        val needsLoad = engine == null || loadedModel?.id != wanted.id
        val userKey = application.getString(R.string.num_threads)
        val installedTranslator = (if (borrowing) everything.firstOrNull { it.fileName == catalogById(set!!.translator).file } else null) ?: store.translator(prefs)
        translatorAvailable = installedTranslator != null
        val wantedTranslator = installedTranslator?.takeIf { translateSetting() !is TranslateSetting.Off }
        val needsTranslator = wantedTranslator?.id != translatorModel?.id
        val pairSides = (translateSetting() as? TranslateSetting.Between)?.let { listOf(it.a, it.b) }
        val wantedSecond = pairSides?.let { secondEarsFor(wanted, it, store.list()) }
        val needsSecond = wantedSecond?.id != secondModel?.id
        if (!needsLoad && !Threads.needsTuning(prefs, userKey, wanted.id) && !needsTranslator && !needsSecond) {
            // nothing to do, which includes the models having been loaded by the Interpreter screen:
            // the key must still come alive
            canTranscribe = engine != null
            return
        }
        busy = true
        canTranscribe = false
        try {
            if (needsLoad) loadModel(store, wanted)
            tuneIfNeeded()
            if (needsSecond) syncSecondEars(wantedSecond, store)
            preloadDetector(store)
            if (needsTranslator) syncTranslator(wantedTranslator, store)
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
            statusText = null
        } finally {
            busy = false
            canTranscribe = engine != null
        }
    }

    // One model in memory at a time: the old one is released before the new one loads.
    private suspend fun loadModel(store: ModelStore, wanted: ModelEntry) =
        withContext(Dispatchers.IO) {
            printMessage("Loading model ${wanted.fileName}...\n")
            statusText = getString(R.string.model_loading)
            engine?.release()
            engine = null
            loadedModel = null
            var entry = wanted
            var note: String? = null
            val context = try {
                store.open(entry)
            } catch (e: Exception) {
                if (entry.builtIn) throw e
                // a model that will not load must not leave the keyboard dead
                Log.w(LOG_TAG, e)
                sharedPref?.edit()?.remove(ACTIVE_MODEL_KEY)?.apply()
                entry = store.list().firstOrNull { it.builtIn } ?: throw e
                note = getString(R.string.model_fallback)
                store.open(entry)
            }
            engine = context
            loadedModel = entry
            statusText = note
            printMessage("Loaded model ${entry.fileName}.\n")
        }

    // First use on a phone with this model (or after "Auto" in settings): time a few thread
    // counts and keep the fastest. The mic button says what is happening while it runs.
    private suspend fun tuneIfNeeded() {
        val prefs = sharedPref ?: return
        val speech = engine ?: return
        val id = loadedModel?.id ?: return
        if (!Threads.needsTuning(prefs, application.getString(R.string.num_threads), id)) return
        if (prefs.getBoolean(Threads.TUNING_STARTED, false)) {
            // the last tune never finished: the process was killed or crashed partway. Do not
            // try again, which could loop; use the cautious default instead.
            val safe = Threads.safeDefault(maxThreads)
            Threads.savePhone(prefs.edit(), safe).remove(Threads.TUNING_STARTED).apply()
            printMessage("Tuning was interrupted last time; using $safe threads\n")
            return
        }
        prefs.edit().putBoolean(Threads.TUNING_STARTED, true).commit()
        try {
            val sample = tuningSample()
            val started = SystemClock.elapsedRealtime()
            statusText = getString(R.string.tuning_start)
            speech.transcribe(sample, 4, "en") // warm-up, so the first trial is not penalized
            val best = pickThreads(
                Threads.fastCores(maxThreads),
                { done, total -> statusText = getString(R.string.tuning_progress, done, total) }
            ) { t ->
                var fastest = Long.MAX_VALUE
                for (run in 1..2) {
                    val t0 = SystemClock.elapsedRealtime()
                    speech.transcribe(sample, t, "en")
                    val ms = SystemClock.elapsedRealtime() - t0
                    fastest = minOf(fastest, ms)
                    if (ms > 2000) break // slow phone: one run per setting keeps the wait short
                }
                printMessage("tune: $t threads -> $fastest ms\n")
                fastest
            }
            Threads.savePhone(prefs.edit(), best).remove(Threads.TUNING_STARTED).apply()
            printMessage("Tuned to $best threads in ${SystemClock.elapsedRealtime() - started} ms\n")
            statusText = getString(R.string.tuned_done, best)
            scope.launch {
                delay(3000)
                if (!busy) statusText = null
            }
        } catch (e: Exception) {
            // an untuned keyboard still works, with the default thread count
            Log.w(LOG_TAG, e)
            prefs.edit().remove(Threads.TUNING_STARTED).apply()
            statusText = null
        }
    }

    // the language to translate into, only when the loaded model can and the person chose one
    private fun translateSetting(): TranslateSetting = TranslateSetting.parse(sharedPref?.getString(TRANSLATE_KEY, ""))

    // What the speech model itself is asked to write in: only a model that can, and only when no
    // translator is loaded to do it better. A pair is always the translator's job.
    private fun translateTo(): String? {
        if (translator != null || engine?.canTranslate != true) return null
        return (translateSetting() as? TranslateSetting.Into)?.code
    }

    // Loads the second set of ears [wanted] for the pair, or lets the loaded one go when none is wanted.
    private suspend fun syncSecondEars(wanted: ModelEntry?, store: ModelStore) = withContext(Dispatchers.IO) {
        if (secondModel?.id != wanted?.id) {
            secondEngine?.release()
            secondEngine = null
            secondModel = null
        }
        if (wanted == null || secondEngine != null) return@withContext
        try {
            secondEngine = store.open(wanted, threadsFor(wanted))
            secondModel = wanted
            printMessage("Loaded ${wanted.fileName} for the other side of the pair.\n")
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
        }
    }

    // Loads the translator [wanted], or lets the loaded one go when nothing is wanted any more.
    private suspend fun syncTranslator(wanted: ModelEntry?, store: ModelStore) = withContext(Dispatchers.IO) {
        if (translatorModel?.id != wanted?.id) {
            translator?.release()
            translator = null
            translatorModel = null
        }
        if (wanted == null || translator != null) return@withContext
        val before = statusText
        statusText = getString(R.string.translator_loading)
        try {
            // the fast cores, not the speech model's tuned count: a text model's pass waits for its
            // slowest thread, and the efficiency cores halve its speed
            translator = store.openTranslator(wanted, Threads.fastCores(maxThreads))
            translatorModel = wanted
            printMessage("Loaded translator ${wanted.fileName}.\n")
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            showNotice(getString(R.string.notice_translator_failed_load))
        }
        statusText = before
    }

    // "Write in" with a translator: the speech model's text goes through the language model. The
    // spoken marks ("question mark") are applied first, in the language spoken, so they are not
    // translated as words; spoken emoji are not, since an emoji is nothing to say across a counter.
    // Null when there is nothing to translate, or the translator failed: then the text is typed as heard.
    private suspend fun translateIfAsked(text: String): String? {
        val llm = translator ?: return null
        val setting = translateSetting()
        // For a pair the side spoken is what the detector or the model found or, failing that, the
        // script of the text: never the "I speak" setting, which a model that hears both sides ignores.
        val spokenLang = when (setting) {
            is TranslateSetting.Between -> detected ?: setting.spokenSideOf(text)
            else -> (detected ?: language()).takeIf { it != "auto" }
        }
        val target = when (setting) {
            is TranslateSetting.Off -> null
            is TranslateSetting.Into -> setting.code.takeIf { it != spokenLang }
            is TranslateSetting.Between -> setting.targetFor(spokenLang, text)
        } ?: return null
        val marksLang = spokenLang ?: "en"
        bigTextLang = target
        val source = SpokenText.punctuation(text, capitalize = true, lang = marksLang).text
        val before = statusText
        statusText = getString(R.string.translating)
        return try {
            val reply = withTimeoutOrNull(ENGINE_TIMEOUT_MS) { Translator.translate(llm, translatorModel?.arch, spokenLang, target, source) }
            if (reply == null) {
                Log.w(LOG_TAG, "the translator gave no answer in $ENGINE_TIMEOUT_MS ms")
                showNotice(getString(R.string.notice_translation_failed))
                null
            } else {
                printMessage("translated [${spokenLang ?: "?"} -> $target]: $reply\n")
                reply.takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            showNotice(getString(R.string.notice_translation_failed))
            null
        } finally {
            statusText = before
        }
    }

    // Quick language list for the mic's left slide: "same as spoken", the pair when a translator is
    // installed, then the recent targets. Empty when nothing here can translate, which turns the slide off.
    fun quickLanguages(): List<Pair<String, String>> {
        if (engine?.canTranslate != true && !translatorAvailable) return emptyList()
        val prefs = sharedPref ?: return emptyList()
        // "Same" is the language being spoken, so that one is not offered again; English always is
        val spoken = language()
        val room = if (translatorAvailable) RECENT_TRANSLATE_MAX - 1 else RECENT_TRANSLATE_MAX
        val targets = (recentTranslateTargets(prefs) + "en").distinct().filter { it != spoken }.take(room)
        val items = mutableListOf("" to application.getString(R.string.quick_same))
        if (translatorAvailable) {
            val pair = Engines.interpreterSet(application, prefs)?.pair ?: PAIR_EN_JA
            val sides = TranslateSetting.parse(pair) as? TranslateSetting.Between
            items += pair to (sides?.let { "${it.a.uppercase()}\u21C4${it.b.uppercase()}" } ?: "EN\u21C4JA")
        }
        items += targets.map { it to it.uppercase() }
        return items
    }

    fun quickLanguageCurrent(): String = sharedPref?.getString(TRANSLATE_KEY, "").orEmpty()

    fun pickQuickLanguage(code: String) {
        val prefs = sharedPref ?: return
        if (code.isEmpty()) prefs.edit().remove(TRANSLATE_KEY).apply()
        else {
            prefs.edit().putString(TRANSLATE_KEY, code).apply()
            if (!code.startsWith("pair:")) rememberTranslateTarget(prefs, code)
        }
        // the translator loads or goes with the choice, without waiting for the keyboard to reopen
        scope.launch { prepare() }
    }

    // slid left on enter: back to the keyboard used before this one
    @Suppress("DEPRECATION")
    fun switchToPreviousKeyboard() {
        val switched = try {
            switchToPreviousInputMethod() || switchToNextInputMethod(false)
        } catch (e: Exception) {
            false
        }
        if (!switched) {
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showInputMethodPicker()
        }
    }

    // With Auto on a Canary model, the detector is loaded with the model rather than on the first
    // dictation, so that one does not pay for it (about a second on a mid-range phone).
    private suspend fun preloadDetector(store: ModelStore) = withContext(Dispatchers.IO) {
        val speech = engine ?: return@withContext
        // a pair with two sets of ears needs the detector whatever the setting says
        val pairNeedsIt = secondEngine != null
        if (langId != null || (!pairNeedsIt && (language() != "auto" || speech.canDetectLanguage))) return@withContext
        val file = store.installed(LANG_ID_FILE) ?: return@withContext
        try {
            langId = LangIdContext.load(file.absolutePath)
            printMessage("Loaded the language detector.\n")
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
        }
    }

    // "Auto" on a model that cannot tell languages apart: the detector decides once per recording,
    // from the first piece it sees, among the languages the model knows. Without the detector
    // installed, English, as before.
    private suspend fun spokenLanguage(data: FloatArray): String {
        val setting = language()
        val speech = engine ?: return setting
        // One model that hears both sides of the pair (Cohere Transcribe) is left to tell them apart
        // itself, whatever "I speak" says; what it found in an earlier piece is kept so the pieces agree.
        val pairSides = (translateSetting() as? TranslateSetting.Between)?.let { listOf(it.a, it.b) }
        if (pairSides != null && secondEngine == null && loadedModel?.hearsAll(pairSides) == true && speech.canDetectLanguage) {
            return detected ?: "auto"
        }
        // A pair with two sets of ears: the detector picks the side, whatever the setting says. With
        // two choices a sure read comes quickly; an unsure piece goes to the main model's side.
        val pair = (translateSetting() as? TranslateSetting.Between)?.takeIf { secondEngine != null }
        if (pair != null) {
            detected?.let { return it }
            val sides = listOf(pair.a, pair.b)
            val heard = detectAmong(data, sides)
            val share = heard?.let { if (it.allowedMass > 0f) it.p / it.allowedMass else 0f } ?: 0f
            val sure = heard != null && share >= PAIR_SURE_SHARE
            val guess = if (sure) heard!!.code else sides.firstOrNull { loadedModel?.hears(it) == true } ?: setting
            if (sure && data.size >= PAIR_LOCK_SAMPLES) detected = guess
            return guess
        }
        if (setting != "auto" || speech.canDetectLanguage) return setting
        detected?.let { return it }
        val heard = detectAmong(data, speech.languages)
        // A doubtful read is not acted on: Canary told the wrong source language writes that
        // language, so English speech came out Spanish once. Only a sure read of enough speech
        // locks the recording; a short or unsure first piece is English for now and the next
        // piece gets another look.
        val sure = heard != null && heard.p >= DETECT_SURE_P
        val guess = if (sure) heard!!.code else "en"
        if (sure && data.size >= DETECT_LOCK_SAMPLES) detected = guess
        return guess
    }

    // The detector's read of [data] among [allowed], loading it on first use; null without it installed.
    private suspend fun detectAmong(data: FloatArray, allowed: List<String>): Detection? = try {
        val file = ModelStore(application).installed(LANG_ID_FILE)
        if (file == null) null else {
            val det = langId ?: LangIdContext.load(file.absolutePath).also { langId = it }
            det.detect(data, allowed)?.also {
                printMessage("language: ${it.code} (p=${"%.2f".format(it.p)}, in-set ${"%.2f".format(it.allowedMass)}, ${data.size / 16} ms)\n")
            }
        }
    } catch (e: Exception) {
        Log.w(LOG_TAG, e)
        null
    }

    // A line over the strip for a moment. Every way a dictation can end with nothing typed says
    // so here, so a silent failure has a name the person can report; the log gets it too.
    var popup by mutableStateOf<String?>(null)
    private var noticeJob: Job? = null
    /** A notice stays about as long as it takes to read: 0.8 s plus 40 ms a character, 1.2 to 3.5 s (or [ms] when given). */
    fun showNotice(text: String, ms: Long = (800 + 40L * text.length).coerceIn(1200, 3500)) {
        Log.w(LOG_TAG, "notice: $text")
        popup = text
        noticeJob?.cancel()
        noticeJob = scope.launch { delay(ms); if (popup == text) popup = null }
    }

    // Double-tap on the mic: the offline agent is not here yet; the strip says so, in the language
    // the person speaks (the "I speak" setting, English when it is Auto).
    fun showAgentPopup() {
        val code = language().takeIf { it != "auto" } ?: "en"
        showNotice(COMING_SOON[code] ?: COMING_SOON["en"]!!, 2600)
    }

    // the names and terms taught in Settings, one per line
    private fun vocabulary(): List<String> =
        sharedPref?.getString(VOCABULARY_KEY, null)?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun language(): String {
        val model = loadedModel ?: return "en"
        return languageFor(model, sharedPref?.getString(LANGUAGE_KEY, "en") ?: "en")
    }

    private fun checkBoolPref(resource: Int): Boolean? {
        return sharedPref?.getBoolean(
            application.getString(resource), false
        )
    }

    private fun printSystemInfo() {
        printMessage(String.format("System Info: %s\n", WhisperContext.getSystemInfo()))
    }

    private suspend fun loadData() {
        printMessage("Loading data...\n")
        try {
            copyAssets()
            prepare()
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
        }
    }

    private fun printMessage(msg: String) {
        Log.d(LOG_TAG, msg)
    }

    private suspend fun copyAssets() = withContext(Dispatchers.IO) {
        modelsPath?.mkdirs()
        samplesPath?.mkdirs()
        //application.copyData("models", modelsPath, ::printMessage)
        //samplesPath?.let { application.copyData("samples", it, ::printMessage) }
        printMessage("All data copied to working directory.\n")
    }

    /** The engine's text for [data], with its special tokens removed; null without an engine. */
    private suspend fun recognize(data: FloatArray): String? {
        val digits = sharedPref?.getBoolean(getString(R.string.digits), true) != false
        val lang = spokenLanguage(data)
        // the piece goes to the ears that hear its language: the second model when the main one does not
        val second = secondEngine
        val heard = if (second != null && loadedModel?.hears(lang) != true && secondModel?.hears(lang) == true) {
            secondLock.withLock { second.hear(data, threadsFor(secondModel), lang, null, vocabulary(), digits) }
        } else {
            engineLock.withLock { engine?.hear(data, threads(), lang, translateTo(), vocabulary(), digits) }
        } ?: return null
        // A model left to tell the language that says what it heard settles it for the rest of the
        // recording, once it has heard enough; for a pair only one of its two sides counts.
        if (lang == "auto" && detected == null && data.size >= DETECT_LOCK_SAMPLES) {
            val sides = (translateSetting() as? TranslateSetting.Between)?.let { listOf(it.a, it.b) }
            heard.language?.takeIf { sides == null || it in sides }?.let {
                detected = it
                printMessage("language: $it (the model's own reading)\n")
            }
        }
        val raw = heard.text.trim()
        // remove special tokens like [MUSIC] or [BLANK_AUDIO]
        // bizarrely, it sometimes also does *music* or (music) so handle these case-s too
        // there's another case with flanking ♪ but it seems slightly different
        return raw.replace(Regex("""\[[-_a-zA-Z0-9 ]*]"""), "")
            .replace(Regex("""\*[-_a-zA-Z0-9 ]*\*"""), "")
            .replace(Regex("""\([-_a-zA-Z0-9 ]*\)"""), "")
    }

    // a piece of a running recording: transcribed now, joined with the rest when the recording stops
    private fun transcribePiece(samples: FloatArray) {
        chunkTexts += scope.async {
            val speech = trimSilence(samples) ?: return@async null
            heardSpeech = true
            try {
                recognize(speech)?.trim()?.takeIf { it.isNotEmpty() }.also { printMessage("piece ${samples.size / 16} ms [speak=${detected ?: language()} write=${translateTo() ?: "same"}]: $it\n") }
            } catch (e: Exception) { Log.w(LOG_TAG, e); null }
        }
    }

    // When the recording stops: wait for the pieces already in flight, do the last one, join, commit.
    private suspend fun finishRecording() {
        if (!canTranscribe) {
            // the mic is disabled while this is false, so a stop here is a stop that raced a load
            Log.w(LOG_TAG, "stopped while not ready (engine loaded: ${engine != null})")
            showNotice(getString(R.string.notice_busy))
            return
        }
        canTranscribe = false
        try {
            val tail = chunker?.flush()
            chunker = null
            val earlier = synchronized(chunkTexts) { chunkTexts.toList().also { chunkTexts.clear() } }
            val start = System.currentTimeMillis()
            printMessage("${earlier.size} pieces done early, ${(tail?.size ?: 0) / 16} ms left\n")
            val parts = mutableListOf<String>()
            // Each piece runs on its own; waiting on it can give up. A model that never answers
            // (a phone thrashing for memory, a native hang) would otherwise hold the key in
            // "transcribing" for good, and every dictation after it would vanish.
            var hung = false
            for (d in earlier) {
                val text = withTimeoutOrNull(ENGINE_TIMEOUT_MS) { d.await() }
                if (text == null && d.isActive) { hung = true; break }
                text?.let { parts += it }
            }
            val tailSpeech = if (hung) null else tail?.let { trimSilence(it) }
            if (tailSpeech != null) {
                heardSpeech = true
                val last = scope.async { recognize(tailSpeech) }
                val text = withTimeoutOrNull(ENGINE_TIMEOUT_MS) { last.await() }
                if (text == null && last.isActive) hung = true
                text?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
            }
            if (hung) {
                Log.w(LOG_TAG, "the model gave no answer in $ENGINE_TIMEOUT_MS ms; dropping it and loading afresh")
                showNotice(getString(R.string.notice_model_hung))
                // the hung call keeps its engine and lock; the service moves on without them
                engineLock = Mutex()
                engine = null
                loadedModel = null
                secondLock = Mutex()
                secondEngine = null
                secondModel = null
                prepare()
                return
            }
            if (parts.isEmpty()) {
                val why = when {
                    engine == null -> R.string.notice_no_model
                    silenced -> R.string.notice_mic_in_use
                    !heardSpeech -> R.string.notice_nothing_heard
                    else -> R.string.notice_nothing_recognized
                }
                printMessage("No speech heard\n")
                showNotice(getString(why)) // stays as long as it takes to read
                canTranscribe = true
                return
            }
            val heard = joinPieces(parts)
            val translated = translateIfAsked(heard)
            if (translated != null) {
                bigText = translated
                commitRecognized(translated, start, verbatim = true)
            } else {
                commitRecognized(heard, start)
            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
            showNotice(getString(R.string.notice_failed))
        }
        canTranscribe = engine != null
    }

    private fun discardPieces() {
        chunker = null
        synchronized(chunkTexts) {
            chunkTexts.forEach { it.cancel() }
            chunkTexts.clear()
        }
    }

    private suspend fun transcribeAudio(data: FloatArray) {
        try {
            printMessage("${data.size / (16000 / 1000)} ms\n")
            printMessage("Transcribing data...\n")
            val start = System.currentTimeMillis()
            commitRecognized(recognize(data), start)
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
        }

        canTranscribe = true
    }

    // spacing, case, spoken marks, then the one commit into the field. [verbatim] text (a translation)
    // skips the case and spoken-mark work, which belongs to the language that was spoken.
    private fun commitRecognized(recognized: String?, start: Long, verbatim: Boolean = false) {
        try {
            var text = recognized
            printMessage(text.toString())
            // swapping words inside a sentence shouldn't leave the model's closing period behind
            val replacedText = replaced
            if (replacedText != null && replacedText.last() !in ".!?") {
                text = text?.trimEnd('.', ',', ';', ':')
            }
            if (verbatim) {
                // written as the translator wrote it
            } else if (checkBoolPref(R.string.casual_mode) == true) {
                printMessage("keeping it casual...\n")
                text = text?.trim()?.lowercase()
                // remove trailing punctuation but not e.g. ! or ?
                if (text?.length!! > 0 && text[text.lastIndex] in charArrayOf('.', ',', ';')) {
                    // < makes the range exclusive instead of inclusive, dropping the last char
                    text = text.slice(0..<text.lastIndex)
                }
            } else {
                val upper = sentenceStart
                if (upper != null) text = text?.let { matchFirstLetterCase(it, upper) }
            }
            // one word is a name or an answer, not a sentence: "Canary", not "Canary."
            if (!verbatim) text = text?.let { withoutLoneWordPeriod(it) }
            // a search bar or address box wants "Maple Street", not "Maple Street."
            if (replaced == null && isSingleLineField(currentInputEditorInfo?.inputType ?: 0)) {
                text = text?.let { withoutClosingPunctuation(it) }
            }
            // "question mark", "smiley face": the words people say for what they cannot type
            var attachLeft = false
            if (!verbatim && text != null && text.isNotEmpty()) {
                // the phrases of the language spoken (detected, or the setting) join the English ones
                val spokenLang = (detected ?: language()).takeIf { it != "auto" } ?: "en"
                if (sharedPref?.getBoolean(getString(R.string.spoken_emoji), true) != false) {
                    text = SpokenText.emoji(text, spokenLang)
                }
                if (sharedPref?.getBoolean(getString(R.string.spoken_punctuation), true) != false) {
                    // the first letter follows the text before the cursor (a continued sentence stays
                    // lowercase); the spoken-mark pass must not put the capital back
                    val capitalize = checkBoolPref(R.string.casual_mode) != true
                    val spoken = SpokenText.punctuation(
                        text, capitalize = capitalize, lang = spokenLang,
                        capitalizeFirst = capitalize && sentenceStart != false,
                    )
                    text = spoken.text
                    attachLeft = spoken.attachLeft && replaced == null
                    if (spoken.bare) {
                        // "space" or "new line" on its own: exactly that, nothing added around it
                        leading = ""
                        trailing = ""
                    } else if (text.endsWith("\n")) {
                        trailing = ""
                    }
                }
                text = SpokenText.chatCase(text)
                if (sharedPref?.getBoolean(getString(R.string.digits), true) != false) text = Numbers.digits(text)
            }
            // add text only if non-empty
            // avoids adding just a single space for empty messages
            if (text?.length!! > 0) {
                // text reaches the field only here, after the checkmark, as one commit
                synchronized(editLock) {
                    val ic = currentInputConnection
                    var deleted = replaced.orEmpty()
                    if (attachLeft && ic != null) {
                        // punctuation goes on the word before the cursor: no space in front of it, and the
                        // space the last dictation left behind comes out
                        leading = ""
                        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                        if (before.endsWith(" ") && before.length == 2 && !before[0].isWhitespace()) {
                            ic.deleteSurroundingText(1, 0)
                            deleted = " "
                        }
                    }
                    // Japanese and Chinese are written without spaces between words
                    if (isCjkText(text)) {
                        leading = ""
                        trailing = ""
                    }
                    val out = leading + text + trailing
                    // the connection to the field can be gone (the page re-rendered, the box closed)
                    // while the keyboard is still up: commitText then goes nowhere, without an error
                    if (ic == null || !ic.commitText(out, 1)) keepUndelivered(out) else pushEdit(out, deleted)
                }
            }
            val elapsed = System.currentTimeMillis() - start
            printMessage("Done ($elapsed ms): \n$text\n")
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
        }
    }

    // Each piece starts with a capital from the model; inside a sentence that is wrong.
    // The field would not take the text (its connection is gone, or it refused): the words are not
    // thrown away, they go on the clipboard, and the strip says so. Clipboard needs the main thread.
    private fun keepUndelivered(text: String) {
        Log.w(LOG_TAG, "the field took no text (${text.length} chars); copied to the clipboard instead")
        scope.launch(Dispatchers.Main) {
            try {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Jargon", text.trim()))
                showNotice(getString(R.string.notice_not_typed_copied))
            } catch (e: Exception) {
                Log.w(LOG_TAG, e)
                showNotice(getString(R.string.notice_not_typed))
            }
        }
    }

    // start, stop and cancel run one after another, so a cancel that lands while a start is still
    // under way waits for it instead of racing it
    private val recordLock = Mutex()

    fun cancelRecord() = scope.launch {
        recordLock.withLock {
        try {
            if (isRecording) {
                if (checkBoolPref(R.string.pause_media) == true) {
                    focusRequest.let { audioManager.abandonAudioFocusRequest(it) }
                }
                recorder.stopRecording()
                isRecording = false
                discardPieces()
            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
            isRecording = false
        }
        }
    }

    // the microphone failed in the middle of a recording: say so, and type what was heard before it did
    private val onError = { e: Exception ->
        scope.launch {
            Log.w(LOG_TAG, e)
            recordLock.withLock {
                if (isRecording) {
                    isRecording = false
                    showNotice(getString(R.string.notice_mic_lost))
                    finishRecording()
                }
            }
        }
    }

    fun toggleRecord() = scope.launch {
        recordLock.withLock {
        try {
            if (isRecording) {
                if (checkBoolPref(R.string.pause_media) == true) {
                    focusRequest.let { audioManager.abandonAudioFocusRequest(it) }
                }
                recorder.stopRecording()
                isRecording = false
                finishRecording()
            } else {
                if (checkBoolPref(R.string.pause_media) == true) {
                    // Request focus
                    val result = audioManager.requestAudioFocus(focusRequest)
                    if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        // Failed to gain audio focus
                        Log.w(LOG_TAG, "Failed to gain audio focus")
                        return@launch
                    }
                }
                leading = ""
                trailing = ""
                sentenceStart = null
                replaced = null
                val file = getTempFileForRecording()
                micLevel = 0f
                detected = null
                heardSpeech = false
                silenced = false
                bigText = null
                discardPieces()
                val pieces = Chunker { transcribePiece(it) }
                chunker = pieces
                try {
                    recorder.startRecording(
                        file, onError, onLevel = { micLevel = it }, onAudio = { buf, n -> pieces.add(buf, n) },
                        onSilenced = { silenced = true; showNotice(getString(R.string.notice_mic_in_use)) },
                    )
                } catch (e: Exception) {
                    // busy, refused, or slow to come up: the key stays idle and the strip says why
                    Log.w(LOG_TAG, e)
                    showNotice(getString(R.string.notice_mic_unavailable))
                    return@launch
                }
                isRecording = true
                recordedFile = file
                // spacing and capitalization are decided here, before any preview is composing
                val inputType = currentInputEditorInfo?.inputType ?: 0
                val before = textBeforeCursor(64)
                val selected = currentInputConnection.getSelectedText(0)?.toString()
                if (!selected.isNullOrEmpty()) {
                    // replace the highlight as-is: no added spaces
                    replaced = selected
                } else if (!isEmailField(inputType)) {
                    // spacing is part of the committed string, not a separate commit
                    val charBefore = before?.lastOrNull()
                    if (charBefore != null && (charBefore.isLetterOrDigit() || charBefore in ".,;:!?)]}")) {
                        leading = " "
                    }
                    val charAfter =
                        currentInputConnection.getTextAfterCursor(1, 0)?.firstOrNull()
                    if (charAfter == null || !(charAfter.isWhitespace() || charAfter in ".,;:!?)]}")) {
                        trailing = " "
                    }
                }
                // a capital only for a known reason: the start of the field, a newline, or . ! ?
                // before the cursor. A field that will not show its text gets lowercase, not the
                // model's habit of capitalizing everything.
                if (!skipsCapitalization(inputType)) {
                    val first = selected?.firstOrNull { !it.isWhitespace() }
                    sentenceStart = when {
                        // replacing a highlight: the new words take the case the old ones had
                        first != null && first.isLetter() -> first.isUpperCase()
                        else -> before?.let { startsSentence(it) } ?: false
                    }
                }

            }
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
            printMessage("${e.localizedMessage}\n")
            isRecording = false
        }
        }
    }

    private suspend fun getTempFileForRecording() = withContext(Dispatchers.IO) {
        File.createTempFile("recording", "wav")
    }

    fun backspace() {
        val ic = currentInputConnection ?: return
        synchronized(editLock) {
            val selected = ic.getSelectedText(0)?.toString()
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                recordDeletion(selected)
                return
            }
            val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (before.isEmpty()) {
                // field doesn't expose its text; fall back to a key event
                sendKeyPress(KeyEvent.KEYCODE_DEL)
                return
            }
            val last = if (before.length >= 2 && Character.isLowSurrogate(before.last()) &&
                Character.isHighSurrogate(before[before.length - 2])
            ) before.takeLast(2) else before.takeLast(1)
            ic.deleteSurroundingTextInCodePoints(1, 0)
            recordDeletion(last)
        }
    }

    fun deleteWord() {
        val ic = currentInputConnection ?: return
        synchronized(editLock) {
            val selected = ic.getSelectedText(0)?.toString()
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
                recordDeletion(selected)
                return
            }
            val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            if (before.isEmpty()) {
                sendKeyPress(KeyEvent.KEYCODE_DEL)
                return
            }
            // skip whitespace before the cursor, then the word itself
            var i = before.length
            while (i > 0 && before[i - 1].isWhitespace()) i--
            while (i > 0 && !before[i - 1].isWhitespace()) i--
            ic.deleteSurroundingTextInCodePoints(before.codePointCount(i, before.length), 0)
            recordDeletion(before.substring(i))
        }
    }

    // pulled up on enter: the settings screen is the app's launcher activity
    fun openSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The Interpreter screen, from the twin-arrow key's drawer: the same pair and models as the keyboard. */
    fun openInterpreter() {
        drawer = false
        startActivity(Intent(this, InterpreterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The readback's text to the clipboard; Android 13 and later show their own "Copied". */
    fun copyBigText() {
        val text = bigText ?: return
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Jargon", text))
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) showNotice(getString(R.string.interp_copied))
        } catch (e: Exception) {
            Log.w(LOG_TAG, e)
        }
    }

    /** The readback read aloud in its language by the phone's own voice. */
    fun speakBigText() {
        val text = bigText ?: return
        val lang = bigTextLang ?: return
        Voice.speak(this, text, lang) { missing -> showNotice(getString(R.string.interp_no_voice, languageName(missing))) }
    }

    fun enter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        val hasAction = action in intArrayOf(
            EditorInfo.IME_ACTION_SEND, EditorInfo.IME_ACTION_SEARCH, EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_DONE, EditorInfo.IME_ACTION_NEXT
        )
        if (hasAction && !noEnterAction) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    // fallback for fields that ignore InputConnection edits
    fun sendKeyPress(key: Int) {
        currentInputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        currentInputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }
}

private fun inputVariation(inputType: Int) = inputType and InputType.TYPE_MASK_VARIATION

private fun isEmailField(inputType: Int) =
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        inputVariation(inputType) in intArrayOf(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        )

private fun isPasswordField(inputType: Int): Boolean {
    val variation = inputVariation(inputType)
    return when (inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_TEXT -> variation in intArrayOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        )
        InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        else -> false
    }
}

// email, URI and password fields keep the model's text as spoken
private fun skipsCapitalization(inputType: Int): Boolean =
    isEmailField(inputType) || isPasswordField(inputType) ||
        (inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            inputVariation(inputType) == InputType.TYPE_TEXT_VARIATION_URI)

// sentence start: empty field, after a newline, or after . ! ? (ignoring spaces and tabs)
private fun startsSentence(before: String): Boolean {
    val t = before.trimEnd { it != '\n' && it.isWhitespace() }
    return t.isEmpty() || t.last() == '\n' || t.last() in SENTENCE_ENDS
}

private suspend fun Context.copyData(
    assetDirName: String, destDir: File, printMessage: suspend (String) -> Unit
) = withContext(Dispatchers.IO) {
    assets.list(assetDirName)?.forEach { name ->
        val assetPath = "$assetDirName/$name"
        Log.v(LOG_TAG, "Processing $assetPath...")
        val destination = File(destDir, name)
        Log.v(LOG_TAG, "Copying $assetPath to $destination...")
        printMessage("Copying $name...\n")
        assets.open(assetPath).use { input ->
            destination.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        Log.v(LOG_TAG, "Copied $assetPath to $destination")
    }
}