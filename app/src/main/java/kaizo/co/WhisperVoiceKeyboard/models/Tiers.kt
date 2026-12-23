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
    val summary: String, // one line under the name
    val about: String, // what the set is like to use: how right, how quick, for which phone
    val note: String? = null,
)

// peak resident memory of the app process on a ThinkPhone (8 GB, its usual apps in the background)
// with both models loaded, after hearing and translating an 8 s sentence, 4 threads (2026-12-22,
// build 30): 1,458 MB with PLaMo 0.8B, 2,597 MB with PLaMo 2B; neither was killed by the system
private const val EN_JA_MID_RAM_MB = 1450
private const val EN_JA_HIGH_RAM_MB = 2600

// The PLaMo figures are from the translator bake-off of 2026-12-22 (kaiboard-out/bench/translator-bakeoff-2026-12-22):
// 40 spoken travel sentences, hand-scored, timed on a ThinkPhone (2022) at 4 threads.
val TIERS = listOf(
    InterpreterTier(
        id = "en-ja-mid", pair = PAIR_EN_JA, name = "Mid quality",
        hearing = "cohere-transcribe-nano", translator = "plamo-3-translate-0.8b",
        ramMb = EN_JA_MID_RAM_MB,
        summary = "PLaMo 0.8B translates: quick and light, with the odd slip",
        about = "The lighter set. PLaMo 3 Translate 0.8B got 39 of 40 spoken travel sentences right in our " +
            "test (one set of directions came out garbled) and took 0.4 s a sentence on a 2022 phone, " +
            "after 0.8 s to hear it, so the translation is on screen about a second after you stop. The " +
            "one for a phone with 6 GB of memory or less, or when speed matters most.",
        note = "Needs a phone from about 2019 or newer.",
    ),
    InterpreterTier(
        id = "en-ja-high", pair = PAIR_EN_JA, name = "High quality",
        hearing = "cohere-transcribe-nano", translator = "plamo-3-translate-2b",
        ramMb = EN_JA_HIGH_RAM_MB,
        summary = "PLaMo 2B translates: every test sentence right; needs a roomy phone",
        about = "The better set. PLaMo 3 Translate 2B got all 40 spoken travel sentences right in our test, " +
            "kept place names, allergies and prices exact, and writes polite Japanese; it took 1.1 to 1.4 s " +
            "a sentence on a 2022 phone, after 0.8 s to hear it. It needs room: on an 8 GB phone it ran " +
            "beside the usual apps in our test, and a phone with less memory may close it.",
        note = "Needs a phone from about 2019 or newer, with 8 GB of memory or more.",
    ),
)

fun tierById(id: String): InterpreterTier? = TIERS.firstOrNull { it.id == id }

/** A catalog entry by its id; the tiers only name entries that exist, which a test checks. */
fun catalogById(id: String): CatalogModel = CATALOG.first { it.id == id }

/** The two models of a tier: the one that hears, then the one that translates. */
val InterpreterTier.parts: List<CatalogModel> get() = listOf(catalogById(hearing), catalogById(translator))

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
