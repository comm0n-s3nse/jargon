package kaizo.co.WhisperVoiceKeyboard.models

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import com.llamacpp.LlmContext
import com.parakeetcpp.ParakeetContext
import com.transcribecpp.TranscribeContext
import kaizo.co.WhisperVoiceKeyboard.engine.TranscribeEngine
import com.whispercpp.whisper.WhisperContext
import kaizo.co.WhisperVoiceKeyboard.engine.KirinkiEngine
import com.kirinki.KirinkiContext
import kaizo.co.WhisperVoiceKeyboard.engine.ParakeetEngine
import kaizo.co.WhisperVoiceKeyboard.engine.SpeechEngine
import kaizo.co.WhisperVoiceKeyboard.engine.WhisperEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

const val ACTIVE_MODEL_KEY = "active_model"
const val LANGUAGE_KEY = "language"
const val TRANSLATOR_KEY = "translator_model" // the id of the text model that translates; unset: the catalog's pick
const val TRANSLATE_KEY = "translate_to" // empty: just transcribe; a code: write in it; a pair: see TranslateSetting
const val PAIR_EN_JA = "pair:en:ja" // "Write in" for two people talking: whichever is heard is written as the other
const val RECENT_TRANSLATE_KEY = "recent_translate_to" // comma list, newest first
val DEFAULT_RECENT_TRANSLATE = listOf("pt", "es", "fr", "de")
const val RECENT_TRANSLATE_MAX = 4

fun recentTranslateTargets(prefs: android.content.SharedPreferences): List<String> {
    val saved = prefs.getString(RECENT_TRANSLATE_KEY, null)?.split(",")?.filter { it.isNotEmpty() }
    return (saved ?: DEFAULT_RECENT_TRANSLATE).take(RECENT_TRANSLATE_MAX)
}

/** The language just chosen goes first in the quick list; the oldest falls off. */
fun rememberTranslateTarget(prefs: android.content.SharedPreferences, code: String) {
    if (code.isEmpty()) return
    val list = (listOf(code) + recentTranslateTargets(prefs).filter { it != code }).take(RECENT_TRANSLATE_MAX)
    prefs.edit().putString(RECENT_TRANSLATE_KEY, list.joinToString(",")).apply()
}

// what the speech language setting offers, "auto" first
val LANGUAGES = listOf(
    "auto" to "Auto-detect", "en" to "English", "pt" to "Portuguese", "es" to "Spanish",
    "fr" to "French", "de" to "German", "it" to "Italian", "nl" to "Dutch", "pl" to "Polish",
    "sv" to "Swedish", "tr" to "Turkish", "ru" to "Russian", "uk" to "Ukrainian",
    "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese", "ar" to "Arabic", "hi" to "Hindi",
)

/** A language's name for a code the short list does not know ("sl" -> "Slovenian"), in the phone's language. */
fun languageName(code: String): String =
    LANGUAGES.firstOrNull { it.first == code }?.second
        ?: java.util.Locale.forLanguageTag(code).getDisplayLanguage().takeIf { it.isNotEmpty() && it != code }
        ?: code.uppercase()

/**
 * The languages to offer for [model]: everything its file says it supports, named and sorted, or
 * the short list when the file says nothing (Whisper's files do not).
 */
fun languagesFor(model: ModelEntry?): List<Pair<String, String>> {
    val listed = model?.languages.orEmpty()
    if (listed.isEmpty()) return LANGUAGES
    return listed.distinct().map { it to languageName(it) }.sortedBy { it.second }
}

enum class ModelFormat { WHISPER_GGML, GGUF, KBIN, UNKNOWN }

/** What a model file is, from its first four bytes. */
fun detectFormat(head: ByteArray): ModelFormat = when {
    head.size < 4 -> ModelFormat.UNKNOWN
    // whisper.cpp files start with the 32-bit magic 0x67676d6c ("ggml"), little-endian
    head[0] == 0x6c.toByte() && head[1] == 0x6d.toByte() &&
        head[2] == 0x67.toByte() && head[3] == 0x67.toByte() -> ModelFormat.WHISPER_GGML
    head[0] == 'G'.code.toByte() && head[1] == 'G'.code.toByte() &&
        head[2] == 'U'.code.toByte() && head[3] == 'F'.code.toByte() -> ModelFormat.GGUF
    // Kirinki's .kbin container: "KBIN"
    head[0] == 'K'.code.toByte() && head[1] == 'B'.code.toByte() &&
        head[2] == 'I'.code.toByte() && head[3] == 'N'.code.toByte() -> ModelFormat.KBIN
    else -> ModelFormat.UNKNOWN
}

/** A file name safe to create in the app's model folder, whatever the picker called it. */
fun safeModelFileName(display: String?): String {
    val base = (display ?: "model").substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').ifEmpty { "model" }
    return if (cleaned.endsWith(".bin", ignoreCase = true)) cleaned else "$cleaned.bin"
}

/** "ggml-small-q5_1.bin" -> "small-q5_1" */
fun labelFor(fileName: String): String =
    fileName.removeSuffix(".bin").removeSuffix(".gguf").removeSuffix(".kbin").removePrefix("ggml-")

/** Gives [name] the extension its format uses: .gguf for GGUF, .bin for whisper's ggml. */
fun withExtensionFor(name: String, format: ModelFormat): String {
    val stem = name.removeSuffix(".bin").removeSuffix(".gguf").removeSuffix(".kbin")
    return stem + when (format) {
        ModelFormat.GGUF -> ".gguf"
        ModelFormat.KBIN -> ".kbin"
        else -> ".bin"
    }
}

/** whisper's English-only models are named like "tiny.en" or "small.en-q5_1". */
fun isEnglishOnly(fileName: String): Boolean = Regex("""\.en([-_.]|$)""").containsMatchIn(labelFor(fileName))

/** The language to ask the model for: English-only models ignore the setting. */
fun languageFor(fileName: String, setting: String): String =
    if (isEnglishOnly(fileName)) "en" else setting

/** The same for an installed model: one that lists a single language is always asked for that one. */
fun languageFor(model: ModelEntry, setting: String): String =
    model.languages.singleOrNull() ?: languageFor(model.fileName, setting)

/** What a model listens to: its file's own list, else what the catalog knows about that file. */
fun languagesOf(fileName: String, info: GgufInfo?): List<String> =
    info?.languages.orEmpty().ifEmpty { catalogFor(fileName)?.languages.orEmpty() }

/** Whether the model hears [lang]: its list says so; no list means any language, or only English for an English-only file. */
fun ModelEntry.hears(lang: String): Boolean = when {
    languages.isNotEmpty() -> lang in languages
    englishOnly -> lang == "en"
    else -> true
}

/** Whether the model hears every one of [langs]: one set of ears for a whole pair (Cohere Transcribe, Whisper). */
fun ModelEntry.hearsAll(langs: List<String>): Boolean = langs.all { hears(it) }

// how narrowly a model listens: a one-language file first, a 99-language one last
private val ModelEntry.specificity: Int
    get() = when {
        englishOnly -> 1
        languages.isNotEmpty() -> languages.size
        else -> 99
    }

/**
 * For "English \u21c4 Japanese" and the like: the installed model to hear the one side of [sides] that
 * [active] does not, the most specialised and smallest of those that do. Null when [active] hears
 * both sides, or neither, or nothing installed hears the missing one.
 */
fun secondEarsFor(active: ModelEntry, sides: List<String>, installed: List<ModelEntry>): ModelEntry? {
    val side = sides.filterNot { active.hears(it) }.singleOrNull() ?: return null
    return installed.filter { it.id != active.id && it.engine != ModelEngine.LLAMA_CPP && it.hears(side) }
        .sortedWith(compareBy({ it.specificity }, { it.sizeBytes })).firstOrNull()
}

data class ModelEntry(
    val id: String, // "asset:<file>" for the bundled model, "file:<name>" for an imported one
    val fileName: String,
    val sizeBytes: Long,
    val builtIn: Boolean,
    val engine: ModelEngine = ModelEngine.WHISPER_CPP, // which of the three engines runs it
    val arch: String? = null, // a GGUF's general.architecture, e.g. "canary"
    val languages: List<String> = emptyList(), // languages the model supports, when its file says
) {
    val label get() = labelFor(fileName)
    val format get() = when {
        fileName.endsWith(".gguf", ignoreCase = true) -> ModelFormat.GGUF
        fileName.endsWith(".kbin", ignoreCase = true) -> ModelFormat.KBIN
        else -> ModelFormat.WHISPER_GGML
    }
    val englishOnly get() = engine == ModelEngine.WHISPER_CPP && isEnglishOnly(fileName)

    /** Canary can translate speech into other languages; the setting only appears for such models. */
    val canTranslate get() = arch == "canary"
}

class ModelImportException(message: String) : Exception(message)

/** The models the keyboard can run: the one bundled in the APK plus any the user adds. */
class ModelStore(private val context: Context) {
    private companion object {
        val headerCache = HashMap<String, GgufInfo?>()
    }

    private val dir = File(context.filesDir, "models").apply { mkdirs() }

    /** The speech models: everything installed except the helpers the catalog marks hidden and the translator. */
    fun list(): List<ModelEntry> =
        listAll().filter { catalogFor(it.fileName)?.hidden != true && it.engine != ModelEngine.LLAMA_CPP }

    /** Every installed text language model, in the catalog's order of preference, then the rest by name. */
    fun translators(): List<ModelEntry> = listAll().filter { it.engine == ModelEngine.LLAMA_CPP }
        .sortedBy { e -> CATALOG.indexOfFirst { it.file == e.fileName }.let { if (it < 0) CATALOG.size else it } }

    /**
     * The translator to use: the one chosen in settings when it is still installed, else the catalog's
     * recommended one, else the first installed; null when there is none.
     */
    fun translator(prefs: SharedPreferences? = null): ModelEntry? {
        val all = translators()
        val saved = prefs?.getString(TRANSLATOR_KEY, null)
        return all.firstOrNull { it.id == saved }
            ?: all.firstOrNull { catalogFor(it.fileName)?.recommended == true }
            ?: all.firstOrNull()
    }

    /** An installed file by name, hidden helpers included, or null. */
    fun installed(fileName: String): File? = File(dir, fileName).takeIf { it.isFile }

    /** The names of the models packed inside this copy of the app (none in the no-model build). */
    private fun bundledNames(): List<String> =
        (context.assets.list("models") ?: emptyArray()).filter { it.endsWith(".bin") || it.endsWith(".gguf") || it.endsWith(".kbin") }

    /**
     * Copies the models packed inside the app into the model folder, once, so they live beside the
     * downloaded ones and survive an update by the small no-model APK (which is then the only update
     * anyone needs: 15 MB instead of 54). Cheap when there is nothing to do.
     */
    fun unpackBundled() {
        for (name in bundledNames()) {
            val target = File(dir, name)
            if (target.isFile && target.length() == assetSize(name)) continue
            val tmp = File(dir, "$name.unpack")
            try {
                context.assets.open("models/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(target)) throw java.io.IOException("could not place $name")
            } catch (e: Exception) {
                tmp.delete()
            }
        }
    }

    /** Whether an update must bring the model along: a packed model this copy has not unpacked yet. */
    fun needsBundledUpdate(): Boolean = bundledNames().any { !File(dir, it).isFile }

    fun listAll(): List<ModelEntry> {
        val added = dir.listFiles { f -> f.isFile && (f.name.endsWith(".bin") || f.name.endsWith(".gguf") || f.name.endsWith(".kbin")) }
            .orEmpty().sortedBy { it.name }
            .mapNotNull { f ->
                val info = headerOf(f)
                val engine = engineFor(f.name, info) ?: return@mapNotNull null // not a model we can run
                // the unpacked copy of the model the app ships with keeps its built-in standing
                val builtIn = CATALOG.any { it.builtIn && it.file == f.name }
                ModelEntry(
                    "file:${f.name}", f.name, f.length(), builtIn = builtIn, engine = engine,
                    arch = info?.architecture, languages = languagesOf(f.name, info)
                )
            }
        // a packed model shows as an asset only until it has been unpacked
        val onlyPacked = bundledNames().filter { name -> added.none { it.fileName == name } }
            .map { ModelEntry("asset:$it", it, assetSize(it), builtIn = true) }
        return onlyPacked + added.filter { it.builtIn } + added.filter { !it.builtIn }
    }

    // GGUF headers are read once per file, not on every redraw of the settings screen
    private fun headerOf(file: File): GgufInfo? {
        if (!file.name.endsWith(".gguf", ignoreCase = true)) return null
        val key = "${file.name}:${file.length()}:${file.lastModified()}"
        return headerCache.getOrPut(key) { Gguf.read(file) }
    }

    /** Whether this phone can run [entry]: the GGUF engines need instructions older chips lack. */
    fun runnable(entry: ModelEntry): Boolean =
        entry.engine == ModelEngine.WHISPER_CPP || CpuFeatures.supportsGguf()

    /** The selected model, falling back to the bundled one if it was removed or cannot run here. */
    /** The model to use, or null when none is installed (a copy that ships without one, before the first download). */
    fun active(prefs: SharedPreferences): ModelEntry? {
        val all = list()
        val saved = prefs.getString(ACTIVE_MODEL_KEY, null)
        return all.firstOrNull { it.id == saved && runnable(it) }
            ?: all.firstOrNull { it.builtIn }
            ?: all.firstOrNull { runnable(it) }
    }

    /** Loads [entry] with the engine its file needs. */
    fun open(entry: ModelEntry, threads: Int = 4): SpeechEngine = when (entry.engine) {
        ModelEngine.WHISPER_CPP -> WhisperEngine(openWhisper(entry))
        ModelEngine.PARAKEET_CPP ->
            ParakeetEngine(ParakeetContext.load(File(dir, entry.fileName).absolutePath))
        ModelEngine.TRANSCRIBE_CPP ->
            TranscribeEngine(TranscribeContext.load(File(dir, entry.fileName).absolutePath, threads))
        ModelEngine.KIRINKI ->
            KirinkiEngine(KirinkiContext.load(File(dir, entry.fileName).absolutePath, threads), languagesOf(entry.fileName, null))
        ModelEngine.LLAMA_CPP -> throw IllegalArgumentException("${entry.fileName} is a translator, not a speech model")
    }

    /** Loads the translator [entry] with [threads] for inference. */
    fun openTranslator(entry: ModelEntry, threads: Int): LlmContext =
        LlmContext.load(File(dir, entry.fileName).absolutePath, threads)

    fun openWhisper(entry: ModelEntry): WhisperContext {
        val file = File(dir, entry.fileName)
        // the built-in model is a file once unpacked (and the only copy after a small update); the asset until then
        return if (file.isFile) WhisperContext.createContextFromFile(file.absolutePath)
        else WhisperContext.createContextFromAsset(context.assets, "models/${entry.fileName}")
    }

    fun remove(entry: ModelEntry) {
        if (!entry.builtIn) File(dir, entry.fileName).delete()
    }

    /** Copies a model the user picked into the app, after checking it is one we can run. */
    suspend fun import(uri: Uri, onProgress: (copied: Long, total: Long) -> Unit): ModelEntry =
        withContext(Dispatchers.IO) {
            var display: String? = null
            var size = -1L
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    display = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            val input = context.contentResolver.openInputStream(uri)
                ?: throw ModelImportException("Couldn't open that file.")
            input.use { stream ->
                val head = ByteArray(4)
                var read = 0
                while (read < 4) {
                    val n = stream.read(head, read, 4 - read)
                    if (n < 0) break
                    read += n
                }
                val format = detectFormat(head)
                if ((format == ModelFormat.GGUF || format == ModelFormat.KBIN) && !CpuFeatures.supportsGguf()) {
                    throw ModelImportException(
                        "This phone's processor is too old to run these models. Whisper models work on every phone."
                    )
                }
                if (format == ModelFormat.UNKNOWN) {
                    throw ModelImportException(
                        "That isn't a model file this keyboard can run (a whisper.cpp .bin, a .gguf, or a Kirinki .kbin)."
                    )
                }
                if (size > 0 && dir.usableSpace < size + 50L * 1024 * 1024) {
                    throw ModelImportException("Not enough free storage for that model.")
                }
                val stem = withExtensionFor(safeModelFileName(display), format)
                var name = stem
                var n = 2
                while (File(dir, name).exists()) {
                    name = withExtensionFor(stem.removeSuffix(".bin").removeSuffix(".gguf").removeSuffix(".kbin") + "-$n", format)
                    n++
                }
                val part = File(dir, "$name.part")
                try {
                    part.outputStream().use { out ->
                        out.write(head, 0, read)
                        var copied = read.toLong()
                        val buffer = ByteArray(1 shl 20)
                        while (true) {
                            val len = stream.read(buffer)
                            if (len < 0) break
                            out.write(buffer, 0, len)
                            copied += len
                            onProgress(copied, size)
                        }
                    }
                    val target = File(dir, name)
                    if (format == ModelFormat.GGUF && engineFor(name, Gguf.read(part)) == null) {
                        throw ModelImportException("That GGUF file's header could not be read, so it was not added.")
                    }
                    if (!part.renameTo(target)) throw ModelImportException("Couldn't save the model.")
                    val info = headerOf(target)
                    ModelEntry(
                        "file:$name", name, target.length(), builtIn = false,
                        engine = engineFor(name, info) ?: ModelEngine.WHISPER_CPP, arch = info?.architecture,
                        languages = languagesOf(name, info)
                    )
                } finally {
                    part.delete()
                }
            }
        }

    /**
     * Saves a model that arrived some other way (a download) into the model folder, checking its
     * SHA-256 against [sha256] as it is written. A file that does not match is deleted.
     */
    suspend fun installVerified(
        input: java.io.InputStream, fileName: String, sha256: String, totalBytes: Long,
        onProgress: (copied: Long, total: Long) -> Unit,
    ): ModelEntry = withContext(Dispatchers.IO) {
        if (totalBytes > 0 && dir.usableSpace < totalBytes + 50L * 1024 * 1024) {
            throw ModelImportException("Not enough free storage for that model.")
        }
        val part = File(dir, "$fileName.part")
        try {
            val actual = part.outputStream().use { out ->
                copyWithSha256(input, out) { copied -> onProgress(copied, totalBytes) }
            }
            if (!actual.equals(sha256, ignoreCase = true)) {
                throw ModelImportException(
                    "The download did not match the checksum this app expects, so it was thrown away."
                )
            }
            val target = File(dir, fileName)
            target.delete()
            if (!part.renameTo(target)) throw ModelImportException("Couldn't save the model.")
            val info = headerOf(target)
            ModelEntry(
                "file:$fileName", fileName, target.length(), builtIn = false,
                engine = engineFor(fileName, info) ?: ModelEngine.WHISPER_CPP, arch = info?.architecture,
                languages = languagesOf(fileName, info)
            )
        } finally {
            part.delete()
        }
    }

    private fun assetSize(name: String): Long = try {
        context.assets.open("models/$name").use { it.available().toLong() }
    } catch (e: Exception) {
        0L
    }
}
