package kaizo.co.WhisperVoiceKeyboard.engine

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.llamacpp.LlmContext
import com.transcribecpp.LangIdContext
import kaizo.co.WhisperVoiceKeyboard.R
import kaizo.co.WhisperVoiceKeyboard.models.ModelEntry
import kaizo.co.WhisperVoiceKeyboard.models.ModelStore
import kaizo.co.WhisperVoiceKeyboard.models.TRANSLATE_KEY
import kaizo.co.WhisperVoiceKeyboard.models.InterpreterTier
import kaizo.co.WhisperVoiceKeyboard.models.LANG_ID_FILE
import kaizo.co.WhisperVoiceKeyboard.models.catalogById
import kaizo.co.WhisperVoiceKeyboard.models.interpreterSet
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import kaizo.co.WhisperVoiceKeyboard.tune.Threads
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "Engines"

/**
 * The loaded models, one set for the whole process. The keyboard service and the Interpreter screen
 * run in the same process and want the same models (the speech model in use, the translator, the
 * second set of ears for a pair, the language detector), which take seconds to load and a gigabyte
 * or more to keep, so whoever comes first loads them and the other finds them here. Settings decide
 * which models are wanted, so the two never disagree about what should be in memory.
 *
 * The keyboard service reads and writes these through delegating properties, so its loading and
 * recovery logic is unchanged; [loadSet] is the Interpreter's way in when the keyboard has loaded
 * nothing yet.
 */
object Engines {
    var speech: SpeechEngine? = null
    var speechModel: ModelEntry? = null
    /** One call into the speech model at a time; replaced when a call never returns. */
    var speechLock = Mutex()
    var second: SpeechEngine? = null
    var secondModel: ModelEntry? = null
    var secondLock = Mutex()
    var translator: LlmContext? = null
    var translatorModel: ModelEntry? = null
    var langId: LangIdContext? = null

    /** Held while models are loaded or let go, so the keyboard and the Interpreter never race. */
    val loadLock = Mutex()

    /** True while an Interpreter screen is up: the keyboard service then leaves the models when it is destroyed. */
    @Volatile var interpreterOpen = false

    /** The pair in "Write in", or null when it is not a pair. */
    fun pair(prefs: SharedPreferences): TranslateSetting.Between? =
        TranslateSetting.parse(prefs.getString(TRANSLATE_KEY, "")) as? TranslateSetting.Between

    /** The Interpreter's set and its pair, from what is installed; null when no set is complete. */
    fun interpreterSet(context: Context, prefs: SharedPreferences): InterpreterTier? =
        interpreterSet(prefs, ModelStore(context).listAll().map { it.fileName }.toSet())

    fun interpreterPair(context: Context, prefs: SharedPreferences): TranslateSetting.Between? =
        interpreterSet(context, prefs)?.let { TranslateSetting.parse(it.pair) as? TranslateSetting.Between }

    /**
     * Loads the Interpreter's set if it is not loaded: the speech model that hears both sides, and the
     * translator. [status] gets a line while a load runs. Returns null when ready, or the reason it is
     * not, for the screen to show. The keyboard's own speech model is not consulted: the set is the
     * Interpreter's, so no keyboard choice can leave it without models.
     */
    suspend fun loadSet(context: Context, prefs: SharedPreferences, status: (String) -> Unit): String? = loadLock.withLock {
        val store = ModelStore(context)
        val files = store.listAll()
        val set = interpreterSet(prefs, files.map { it.fileName }.toSet())
            ?: return@withLock context.getString(R.string.interp_needs_set)
        val wanted = files.first { it.fileName == catalogById(set.hearing).file }
        val wantedTranslator = files.first { it.fileName == catalogById(set.translator).file }
        val cores = Runtime.getRuntime().availableProcessors()
        try {
            if (speech == null || speechModel?.id != wanted.id) {
                status(context.getString(R.string.model_loading))
                speech?.release()
                speech = null
                speechModel = null
                speech = store.open(wanted)
                speechModel = wanted
            }
            if (translator == null || translatorModel?.id != wantedTranslator.id) {
                status(context.getString(R.string.translator_loading))
                translator?.release()
                translator = null
                translatorModel = null
                // the fast cores, as the keyboard does: a text model's pass waits for its slowest thread
                translator = store.openTranslator(wantedTranslator, Threads.fastCores(cores))
                translatorModel = wantedTranslator
            }
            // the words usually say which side spoke; the audio detector, when it is installed for
            // the keyboard's "I speak: Auto", is loaded as the fallback for a word or two
            val detectorFile = store.installed(LANG_ID_FILE)
            if (detectorFile != null && langId == null) {
                status(context.getString(R.string.model_loading))
                langId = LangIdContext.load(detectorFile.absolutePath)
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, e)
            context.getString(R.string.interp_load_failed, e.localizedMessage ?: e.javaClass.simpleName)
        }
    }
}
