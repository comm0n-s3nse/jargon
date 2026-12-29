package kaizo.co.WhisperVoiceKeyboard.models

import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting

/**
 * A set for talking across a language pair: the speech model that hears both languages and tells
 * them apart, and the text model that writes what it heard in the other one. Chosen as one thing in
 * Settings, so nobody has to know it takes two models. A pair's tiers are steps of quality: the same
 * speech model with a bigger or a smaller translator. Other pairs get their own tiers here.
 */
data class InterpreterTier(
    val id: String,
    val pair: String, // the "Write in" value it sets, such as [PAIR_EN_JA]
    val name: String, // "High quality"
    val hearing: String, // the catalog id of the speech model
    val translator: String, // the catalog id of the text model
    val ramMb: Int, // both loaded, while hearing and translating
    val minGb: Int, // the phone's memory as sold, at the least; below it the set is not offered as a fit
    val fineGb: Int, // the phone's memory at which the set runs beside other apps without worry
    val summary: String, // one line under the name
    val about: String, // what the set is like to use: how right, how quick, for which phone
    val note: String? = null,
    val detector: String? = null, // the catalog id of the language detector, for a speech model that does not say which language it heard
)

// peak resident memory of the app process on a ThinkPhone (8 GB, its usual apps in the background)
// with both models loaded, after hearing and translating an 8 s sentence, 4 threads (2026-12-22,
// build 30): 1,458 MB with PLaMo 0.8B, 2,597 MB with PLaMo 2B; neither was killed by the system
private const val EN_JA_MID_RAM_MB = 1450
private const val EN_JA_HIGH_RAM_MB = 2600

// How much memory a phone should have for each set, as sold (6 GB, 8 GB, 12 GB). A judgment from the
// peaks above and from daily use, not a measurement: the 2.6 GB set survived a test on an 8 GB phone
// beside its usual apps, but Will found it too heavy for everyday use there (2026-12-23), so an 8 GB
// phone is steered to the lighter set and the heavier one is for 12 GB and up.
private const val EN_JA_MID_MIN_GB = 4
private const val EN_JA_MID_FINE_GB = 6
private const val EN_JA_HIGH_MIN_GB = 8
private const val EN_JA_HIGH_FINE_GB = 12

// The PLaMo figures are from the translator bake-off of 2026-12-22 (kaiboard-out/bench/translator-bakeoff-2026-12-22):
// 40 spoken travel sentences, hand-scored, timed on a ThinkPhone (2022) at 4 threads.
// Measured 2026-12-29 on the ThinkPhone through the Interpreter: peak resident memory of the app with
// Kirinki Global and PLaMo 0.8B loaded after three Japanese and three English clips of 6 to 14 s:
// 1,154 MB (1.10 GB resident after). Heard in 0.4 to 0.9 s, translated in 0.5 s (to English) and
// 0.9 to 1.0 s (to Japanese).
private const val EN_JA_LIGHT_RAM_MB = 1150
private const val EN_JA_LIGHT_MIN_GB = 3
private const val EN_JA_LIGHT_FINE_GB = 4

val TIERS = listOf(
    InterpreterTier(
        id = "en-ja-light", pair = PAIR_EN_JA, name = "Light",
        hearing = "kirinki-global", translator = "plamo-3-translate-0.8b",
        ramMb = EN_JA_LIGHT_RAM_MB, minGb = EN_JA_LIGHT_MIN_GB, fineGb = EN_JA_LIGHT_FINE_GB,
        summary = "Kirinki hears, PLaMo 0.8B translates: the lightest set, about 1.2 GB while it runs",
        about = "The lightest set: Kirinki Global, Cohere Nano distilled into 139 MB, hears both sides and tells " +
            "them apart, and PLaMo 3 Translate 0.8B writes the other one. On our clips Kirinki heard Japanese a " +
            "touch better than Nano and English a point worse. On a 2022 phone a 12-second Japanese sentence " +
            "was heard in 0.7 s and in English 0.5 s later; English into Japanese took 0.9 s and 1.0 s. " +
            "About 1.2 GB of memory while it runs, a third less than the Mid set. Comfortable from 4 GB.",
        note = "Needs a phone from about 2019 or newer.",
    ),
    InterpreterTier(
        id = "en-ja-mid", pair = PAIR_EN_JA, name = "Mid quality",
        hearing = "cohere-transcribe-nano", translator = "plamo-3-translate-0.8b",
        ramMb = EN_JA_MID_RAM_MB, minGb = EN_JA_MID_MIN_GB, fineGb = EN_JA_MID_FINE_GB,
        summary = "PLaMo 0.8B translates: quick and light, with the odd slip",
        about = "The lighter set. PLaMo 3 Translate 0.8B got 39 of 40 spoken travel sentences right in our " +
            "test (one set of directions came out garbled) and took 0.4 s a sentence on a 2022 phone, " +
            "after 0.8 s to hear it, so the translation is on screen about a second after you stop. The " +
            "one for a phone with 8 GB of memory or less, or when speed matters most.",
        note = "Needs a phone from about 2019 or newer.",
    ),
    InterpreterTier(
        id = "en-ja-high", pair = PAIR_EN_JA, name = "High quality",
        hearing = "cohere-transcribe-nano", translator = "plamo-3-translate-2b",
        ramMb = EN_JA_HIGH_RAM_MB, minGb = EN_JA_HIGH_MIN_GB, fineGb = EN_JA_HIGH_FINE_GB,
        summary = "PLaMo 2B translates: every test sentence right; needs a roomy phone",
        about = "The better set. PLaMo 3 Translate 2B got all 40 spoken travel sentences right in our test, " +
            "kept place names, allergies and prices exact, and writes polite Japanese; it took 1.1 to 1.4 s " +
            "a sentence on a 2022 phone, after 0.8 s to hear it. It needs room: best with 12 GB of memory " +
            "or more. On an 8 GB phone it ran beside the usual apps in our test, but it is tight there in " +
            "daily use, and a phone with less memory will close it.",
        note = "Needs a phone from about 2019 or newer, with 12 GB of memory to be comfortable; 8 GB is tight.",
    ),
) + listOf("pt", "es", "fr", "de", "it").map { hySet(it, hearing = "cohere-transcribe-nano") } +
    // Parakeet Redux hears Slovene and 24 other European languages
    hySet("sl", hearing = "parakeet-redux")

// Measured 2026-12-26 on the ThinkPhone (8 GB): peak resident memory of the app with Cohere Nano, the
// 27 MB detector and Hy-MT3 1.8B Q4_K_M loaded, after six Portuguese sentences of 8 to 14 s through the
// Interpreter: 2,250 MB (2.16 GB resident after). Heard in 0.7 to 2.2 s, translated in 2.0 to 3.6 s.
private const val HY_SET_RAM_MB = 2250
private const val HY_SET_MIN_GB = 6
private const val HY_SET_FINE_GB = 8

/**
 * A pair of English and [lang] translated by Hy-MT3 1.8B, Tencent's small translation model. One set
 * per pair. In the pass of 2026-12-26 (kaiboard-out/bench/translator-pass-2026-12-26) it was level
 * with Qwen3 4B on 40 Portuguese travel sentences (36 right each) in a fifth of the time and half the
 * memory; the other five languages have not been through the test. Every one of these pairs is two
 * Latin-script languages, which the script cannot tell apart as it does Japanese from English, and
 * neither Cohere Nano nor Parakeet says which language it heard (the language is an input token in
 * Cohere's prompt, never an output; seen 2026-12-26), so the words themselves decide the side
 * (LanguageGuess), with the keyboard's 27 MB audio detector as a fallback when it is installed.
 */
private fun hySet(lang: String, hearing: String) = InterpreterTier(
    id = "en-$lang-hymt", pair = "pair:en:$lang", name = "Hy-MT3",
    hearing = hearing, translator = "hy-mt3-1.8b",
    ramMb = HY_SET_RAM_MB, minGb = HY_SET_MIN_GB, fineGb = HY_SET_FINE_GB,
    summary = "Hy-MT3 translates: quick, light, 36 of 40 Portuguese test sentences right",
    about = "${catalogById(hearing).name} hears both languages, the words tell them apart, and Hy-MT3 1.8B, " +
        "Tencent's small translation model, writes the other one. On 40 Portuguese travel sentences it got " +
        "36 right, level with the 4B general model we tried, and on a 2022 phone the translation is on " +
        "screen 2 to 4 s after the hearing, which takes 1 to 2 s. The other languages of these pairs " +
        "have not been through the test yet. " +
        "It writes Brazilian Portuguese unless asked otherwise. Comfortable from 8 GB of memory; 6 GB is tight.",
    note = "Needs a phone from about 2019 or newer, with 8 GB of memory to be comfortable; 6 GB is tight.",
)

fun tierById(id: String): InterpreterTier? = TIERS.firstOrNull { it.id == id }

/** The complete set to use for [pair] on this phone: the one the phone is steered to if complete, else the first complete one. */
fun bestSetFor(pair: String, installedFiles: Set<String>, phoneGb: Int): InterpreterTier? {
    val complete = TIERS.filter { t -> t.pair == pair && t.parts.all { it.file in installedFiles } }
    val steered = recommendedTier(pair, phoneGb)
    return complete.firstOrNull { it.id == steered?.id } ?: complete.firstOrNull()
}

/** Makes [t] the Interpreter's set, and its translator the keyboard's. [installed] is the phone's model list. */
fun chooseSet(prefs: android.content.SharedPreferences, t: InterpreterTier, installed: List<ModelEntry>): Boolean {
    val words = installed.firstOrNull { it.fileName == catalogById(t.translator).file } ?: return false
    prefs.edit().putString(INTERP_SET_KEY, t.id).putString(TRANSLATOR_KEY, words.id).apply()
    return true
}

/** The id of the set the Interpreter uses, kept apart from the keyboard's own speech model. */
const val INTERP_SET_KEY = "interpreter_set"

/**
 * The Interpreter's set: the one chosen, if both its models are among [installedFiles], else the
 * first set that is complete, else null. The keyboard borrows it while "Write in" is the set's pair,
 * and its twin-arrow key shows whenever this is not null.
 */
fun interpreterSet(prefs: android.content.SharedPreferences, installedFiles: Set<String>): InterpreterTier? =
    interpreterSet(prefs.getString(INTERP_SET_KEY, null), installedFiles)

fun interpreterSet(chosenId: String?, installedFiles: Set<String>): InterpreterTier? {
    val usable = TIERS.filter { t -> t.parts.all { it.file in installedFiles } }
    return usable.firstOrNull { it.id == chosenId } ?: usable.firstOrNull()
}

/** How a set sits on a phone with [phoneGb] of memory as sold: comfortably, tightly, or not at all. */
enum class TierFit { FINE, TIGHT, SMALL }

fun InterpreterTier.fitOn(phoneGb: Int): TierFit = when {
    phoneGb >= fineGb -> TierFit.FINE
    phoneGb >= minGb -> TierFit.TIGHT
    else -> TierFit.SMALL
}

/**
 * The set to steer a phone with [phoneGb] of memory to: the best one that sits comfortably on it,
 * or the lightest one when none does. Null for a pair with no tiers.
 */
fun recommendedTier(pair: String, phoneGb: Int): InterpreterTier? {
    val tiers = TIERS.filter { it.pair == pair }
    return tiers.filter { it.fitOn(phoneGb) == TierFit.FINE }.maxByOrNull { it.ramMb } ?: tiers.minByOrNull { it.ramMb }
}

/**
 * Whether a model is the one to recommend on a phone with [phoneGb] of memory: a translator that
 * belongs to sets follows the set the phone is steered to, so the badge never contradicts the set
 * rows; any other model keeps the catalog's word. On a chip without the 8-bit dot-product
 * instructions ([gguf] false: parakeet.cpp and transcribe.cpp cannot run there, see
 * [CpuFeatures.supportsGguf]) only the whisper fallback is recommended, whatever the memory.
 */
fun CatalogModel.recommendedOn(phoneGb: Int, gguf: Boolean = true): Boolean {
    if (!gguf) return recommendedWithoutGguf
    val sets = TIERS.filter { it.translator == id }
    return if (sets.isEmpty()) recommended && phoneGb >= recommendedFromGb && phoneGb < recommendedBelowGb
    else sets.map { it.pair }.distinct().any { recommendedTier(it, phoneGb)?.translator == id }
}

// the sizes phones are sold in
private val SOLD_GB = listOf(1, 2, 3, 4, 6, 8, 12, 16, 24, 32)

/**
 * A phone's memory as it is sold, in GB, from what Android reports: the kernel, the modem and the
 * graphics keep a share before Android counts, so an 8 GB phone reports about 7.1 GiB and a 12 GB
 * one about 10.8. The next sold size up is the one on the box.
 */
fun soldGb(totalBytes: Long): Int {
    val gib = totalBytes / (1L shl 30).toDouble()
    return SOLD_GB.firstOrNull { it >= gib } ?: kotlin.math.ceil(gib).toInt()
}

/** A catalog entry by its id; the tiers only name entries that exist, which a test checks. */
fun catalogById(id: String): CatalogModel = CATALOG.first { it.id == id }

/** The two models of a tier: the one that hears, then the one that translates. */
val InterpreterTier.parts: List<CatalogModel> get() = listOfNotNull(catalogById(hearing), catalogById(translator), detector?.let { catalogById(it) })

/**
 * The tier the current choices amount to, if they amount to one: the active speech model, the
 * translator in use and "Write in" all match it. Null otherwise, so the rows show nothing chosen.
 */
fun tierFor(activeFile: String?, translatorFile: String?, translateTo: String?): InterpreterTier? =
    TIERS.firstOrNull {
        catalogById(it.hearing).file == activeFile && catalogById(it.translator).file == translatorFile && it.pair == translateTo
    }

/** "English \u21c4 Japanese": the name of a pair setting such as [PAIR_EN_JA]. */
fun pairLabel(pair: String): String =
    (TranslateSetting.parse(pair) as? TranslateSetting.Between)?.let { "${languageName(it.a)} \u21c4 ${languageName(it.b)}" } ?: pair
