package kaizo.co.WhisperVoiceKeyboard.models

/**
 * A speech model the app recommends: what it is, what it costs to run, and where it comes from.
 * A model is recognized as installed by its file name, so one added by hand through the file
 * picker, with the same name, shows up here too.
 */
data class CatalogModel(
    val id: String,
    val name: String,
    val by: String,
    val file: String,
    val ramMb: Int, // memory while running, measured on a phone (about, and it grows with long audio)
    val summary: String, // one line for the list
    val about: String, // a sentence or two for the download screen
    val credit: String, // the credit its license asks for, shown before downloading
    val url: String? = null, // null: built in, or not downloadable yet
    val sha256: String? = null,
    val sizeBytes: Long = 0,
    val builtIn: Boolean = false,
    val note: String? = null,
    val engine: ModelEngine = ModelEngine.WHISPER_CPP, // which engine runs this file
    val translates: Boolean = false, // listed under "Translation model": it writes in a language you choose
    val recommended: Boolean = false, // the one to get, for a phone with the room: said so in its row
    val recommendedFromGb: Int = 0, // recommended only on a phone sold with at least this much memory
    val recommendedBelowGb: Int = Int.MAX_VALUE, // and with less than this: the lighter pick below, the better one above
    val recommendedWithoutGguf: Boolean = false, // the pick on a chip without the 8-bit dot-product instructions the GGUF engines need
    val hidden: Boolean = false, // not a speech model: never listed or selectable, fetched when a setting needs it
    val languages: List<String> = emptyList(), // what it listens to, for a file whose header does not say
    val translator: Boolean = false, // not a speech model: the text model that translates what one heard
    val shelf: Boolean = false, // kept, not featured: offered only under "Other models" on the Downloads page; once installed, listed like any model
) {
    val downloadable get() = url != null
    val needsGguf get() = engine != ModelEngine.WHISPER_CPP
}

private const val HF = "https://huggingface.co"

// peak memory of transcribe.cpp's CLI on a ThinkPhone, 7.5 s clip: 1237 MB (Q4_K_M, 4 threads)
private const val CANARY_RAM_MB = 1250
// peak resident memory of transcribe.cpp's CLI on a OnePlus 15, 7.5 s clip, Q8_0, 4 threads
private const val CANARY_180M_RAM_MB = 390
// Parakeet Redux: fresh app process peak 657 MB with only this model loaded, less the app's ~260 MB
// (build 51, 2026-12-24). The packed file stays resident beside the unpacked planes, so more than its size.
private const val REDUX_RAM_MB = 400
// peak resident memory of parakeet.cpp's CLI on a OnePlus 15, 6.8 s clip, Q8_0, 4 threads: 953 MB
private const val PARAKEET_JA_RAM_MB = 950
// peak resident memory of the app process on a ThinkPhone with only this model loaded, 4 to 12 s clips,
// Q8_0, 4 threads: 824 to 859 MB, less the app's own 260 MB (2026-12-22, build 30). transcribe.cpp 0.6.0
// maps the file into memory, so most of this is file-backed pages the phone can drop and read again.
private const val COHERE_NANO_RAM_MB = 600
private const val KIRINKI_RAM_MB = 220 // the runtime's own process on the ThinkPhone, 71 clips, 4 threads: 213 MB resident, 221 MB peak (2026-12-28)
// peak resident memory of the app process on a OnePlus 15 with only the translator loaded, after two
// translations: 3.2 GB, less the app's own 0.3 GB (Q4_K_M, 1024-token context, 512 batch, 4 threads)
private const val QWEN3_4B_RAM_MB = 2900
private const val HYMT3_RAM_MB = 1600 // llama-server with the weights in memory, ThinkPhone, 2026-12-26: 1,562 MB resident
// peak resident memory of llama.cpp's server on a ThinkPhone, 40 sentences, Q4_0, 1024-token context,
// 4 threads: 1.93 GB for the 2B, 0.67 GB for the 0.8B (translator bake-off, 2026-12-22)
private const val PLAMO_2B_RAM_MB = 1950
private const val PLAMO_08B_RAM_MB = 700

// RAM figures are peak resident memory measured on phones for a 7.5 s clip, rounded (see each model's
// note in KAIBOARD.md); the
// download sizes and checksums are those of the files that were tested with this app.
/** The language detector that gives Canary its "Auto": VoxLingua107, 107 languages, 27 MB. */
const val LANG_ID_FILE = "lang-id-voxlingua107-ecapa-Q8_0.gguf"

val CATALOG = listOf(
    CatalogModel(
        id = "lang-id", name = "Language detector", by = "SpeechBrain",
        file = LANG_ID_FILE, ramMb = 60,
        summary = "Tells which language is being spoken",
        about = "Not a speech model: it listens to the first moment of a dictation and tells Canary " +
            "which of its languages you are speaking, so \"I speak\" can be Auto.",
        credit = "VoxLingua107 ECAPA-TDNN by SpeechBrain, Apache 2.0, converted for transcribe.cpp by handy-computer.",
        url = "$HF/handy-computer/lang-id-voxlingua107-ecapa-gguf/resolve/main/$LANG_ID_FILE",
        sha256 = "063e6cb0af3d53085fc7d68356dfde5ecee2ffa7bc79855f7e4ff930081bfe3a",
        sizeBytes = 26_693_632,
        engine = ModelEngine.TRANSCRIBE_CPP,
        hidden = true,
    ),
    CatalogModel(
        id = "whisper-tiny", name = "Whisper Tiny", by = "OpenAI",
        // 8-bit quantized: 44 MB instead of 78, a fifth faster, 30 MB less memory, same output on test speech
        file = "ggml-tiny.en-q8_0.bin", ramMb = 180, builtIn = true,
        recommendedWithoutGguf = true, // whisper.cpp runs on any chip; the GGUF engines do not
        summary = "English only",
        about = "Small and quick, English only; built in when the app ships with a model, so the keyboard " +
            "works before anything is downloaded. On 71 clips of unscripted street English it made 20.9% " +
            "word errors, where Parakeet Redux made 11.6% and Cohere Nano 8.5%.",
        credit = "Whisper by OpenAI, MIT license, converted for whisper.cpp.",
        // the same file scripts/fetch-model.sh bundles; a copy built without it downloads it here
        url = "$HF/ggerganov/whisper.cpp/resolve/main/ggml-tiny.en-q8_0.bin",
        sha256 = "5bc2b3860aa151a4c6e7bb095e1fcce7cf12c7b020ca08dcec0c6d018bb7dd94",
        sizeBytes = 43_550_795,
    ),
    CatalogModel(
        id = "fluid-speech-mini", name = "Fluid Speech Mini", by = "FluidVoice",
        file = "fluid-speech-mini-q2k-q4k.gguf", ramMb = 450,
        summary = "English, language auto-detect (beta)",
        about = "Quick on short dictation, with punctuation. Trained for English; it also follows " +
            "other languages, which its authors have not measured.",
        credit = "Fluid Speech Mini by FluidVoice, built on NVIDIA Parakeet TDT 0.6B v3. CC BY 4.0.",
        url = "$HF/FluidVoice-Labs/fluid-speech-mini-gguf/resolve/main/fluid-speech-mini-q2k-q4k.gguf",
        sha256 = "f0796bf40274cc49d3db58563c23cd024b52ca7e2ae4749ccf27af85841726b5",
        sizeBytes = 347_357_184,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.PARAKEET_CPP,
        shelf = true, // beta, and Cohere Nano and Canary cover its languages
    ),
    CatalogModel(
        id = "canary-180m", name = "Canary 180M Flash", by = "NVIDIA",
        file = "canary-180m-flash-Q8_0.gguf", ramMb = CANARY_180M_RAM_MB,
        summary = "English and 4 European languages",
        about = "The small Canary: listens in English, German, Spanish or French and can translate " +
            "between them. On a 2025 phone it finished a minute of dictation half a second after " +
            "the stop, with cleaner text than Whisper Tiny. One caution from our tests: on recordings of " +
            "street conversation with crowd noise and hesitations it returned nothing at all for more than " +
            "half of the 9 to 14 s clips, where Cohere Nano and Parakeet Redux heard every one; short clean " +
            "sentences are fine. Parakeet Redux, the same size, heard every one of those clips.",
        shelf = true,
        credit = "Canary-180M-Flash by NVIDIA, CC BY 4.0, converted for transcribe.cpp by handy-computer.",
        url = "$HF/handy-computer/canary-180m-flash-gguf/resolve/main/canary-180m-flash-Q8_0.gguf",
        sha256 = "f942ab746040b531a29ab78ca3afc8dc9564efd8e4c942b5541e53644be9c408",
        sizeBytes = 218_447_648,
        engine = ModelEngine.TRANSCRIBE_CPP,
    ),
    CatalogModel(
        id = "parakeet-ja", name = "Parakeet 0.6B Japanese", by = "NVIDIA",
        file = "tdt_ctc-0.6b-ja-q8_0.gguf", ramMb = PARAKEET_JA_RAM_MB,
        summary = "Japanese only, with punctuation",
        about = "NVIDIA's Japanese model, trained on 35,000 hours of natural Japanese speech. It writes " +
            "\u3002 and \u3001 itself, and some words may come out in kana rather than kanji. On read speech " +
            "it comes within about a point of Whisper Large's accuracy, and on a 2025 phone a seven-second " +
            "sentence was on screen about a second after the stop. Japanese only; a big download that needs " +
            "a roomy phone.",
        credit = "Parakeet-TDT_CTC-0.6B-ja by NVIDIA, CC BY 4.0, converted for parakeet.cpp by kun432.",
        url = "$HF/kun432/parakeet-cpp-ja-gguf/resolve/main/tdt_ctc-0.6b-ja-q8_0.gguf",
        sha256 = "21372517c9e27e869aa4b7086734d7de23bb55aab9b6e408ad25fa134bd61394",
        sizeBytes = 927_021_216,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.PARAKEET_CPP,
        languages = listOf("ja"),
        shelf = true, // Cohere Nano heard Japanese better on our street-interview clips, in two thirds of the time
    ),
    CatalogModel(
        id = "cohere-transcribe-nano", name = "Cohere Transcribe 2.0 Nano", by = "Cohere",
        file = "cohere-transcribe-2.0-nano-Q8_0.gguf", ramMb = COHERE_NANO_RAM_MB,
        summary = "English, Japanese and 12 more; tells them apart itself",
        // the Japanese figures are from the ears bake-off of 2026-12-22 (kaiboard-out/bench/ears-bakeoff-2026-12-22):
        // 120 subtitle-cut clips, character error rate against the captions and against the models' consensus
        about = "Cohere's small speech model hears 14 languages, English and Japanese among them, and works " +
            "out which one is being spoken, so two people can talk through it with nothing to switch. On " +
            "120 clips of Tokyo and Hokkaido street interviews it heard Japanese better than the Japanese-only " +
            "Parakeet, and nearly as well as the best Japanese model we tried, in two thirds of the time. " +
            "English came out word for word on our test clips. An eight-second sentence took 0.8 s on a " +
            "2022 phone, and it loads in a blink. On 71 clips of unscripted street English it made fewer " +
            "mistakes than any other model we tried: 8.5% of words, against Parakeet Redux's 11.6%.",
        recommended = true, recommendedFromGb = 6,
        credit = "Cohere Transcribe 2.0 Nano by Cohere, Apache 2.0, converted for transcribe.cpp by handy-computer.",
        url = "$HF/handy-computer/cohere-transcribe-2.0-nano-gguf/resolve/main/cohere-transcribe-2.0-nano-Q8_0.gguf",
        sha256 = "2afb16bce03e75f2c25aefc3dbc0eaba8734a98a6ddb3bba50147d6b6fcbcd89",
        sizeBytes = 527_797_280,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.TRANSCRIBE_CPP,
    ),
    CatalogModel(
        id = "kirinki-global", name = "Kirinki Global", by = "Feanor Labs",
        file = "kirinki-global-v1.kbin", ramMb = KIRINKI_RAM_MB,
        summary = "Cohere Nano's ears in 139 MB: English, Japanese, Portuguese and 9 more",
        // measured 2026-12-28 (kaiboard-out/bench/ears-pass-2026-12-24/README.md, Kirinki section)
        about = "Cohere Transcribe 2.0 Nano distilled by Feanor Labs into a quarter of the size, with the " +
            "same 12 languages that matter most here (Dutch and Greek dropped; no Slovene). On our street " +
            "clips it made 9.8% word errors in English against Nano's 8.5%, 14.6% in Portuguese against " +
            "14.7%, and slightly fewer character errors than Nano in Japanese; on a 2022 phone it heard a " +
            "13-second clip in 0.8 s using about 220 MB of memory. It tells the 12 languages apart itself " +
            "and takes no vocabulary. Downloaded as a 133 MB zip.",
        credit = "Kirinki-Global by Feanor Labs, Apache 2.0, a distillation of Cohere Transcribe 2.0 Nano by Cohere (Apache 2.0).",
        url = "$HF/FeanorLabs/Kirinki-Global/resolve/main/portable/kirinki-global-v1.zip",
        sha256 = "d306e155b15787e1377e360eee16c978c4688ed9dd666cf6cd9229a87d32049e", // of the .kbin inside, as its manifest states
        sizeBytes = 138_551_104,
        recommended = true, recommendedBelowGb = 6, // Will's call, 2026-12-29: Nano's quality at a quarter of the memory
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.KIRINKI,
        languages = listOf("en", "es", "fr", "de", "it", "pt", "pl", "zh", "ja", "ko", "ar", "vi"),
    ),
    CatalogModel(
        id = "parakeet-redux", name = "Parakeet Redux", by = "Moondream",
        file = "redux-packed.gguf", ramMb = REDUX_RAM_MB,
        summary = "English and 24 more European languages in 213 MB; Portuguese and Slovene among them",
        // measured in the speech model pass of 2026-12-24 (kaiboard-out/bench/ears-pass-2026-12-24)
        about = "Moondream's compact remake of NVIDIA's Parakeet 0.6B v3: the same 25 European languages " +
            "in a 213 MB file, with the encoder stored as three-valued weights. On our test phone it heard " +
            "a four-second English sentence in 0.36 s, as quick as Cohere Nano. On 71 clips of unscripted " +
            "street English it made the same errors as the 941 MB original (11.6% of words against 11.7%; " +
            "Cohere Nano 8.5%), and on European Portuguese street talk it was within a point of it. Not " +
            "validated against NVIDIA's own runtime, and it does not hear Japanese.",
        credit = "Parakeet Redux by Moondream, from Parakeet TDT 0.6B v3 by NVIDIA, CC BY 4.0; converted and packed for parakeet.cpp by mudler.",
        url = "$HF/mudler/parakeet-cpp-gguf/resolve/main/redux-packed.gguf",
        sha256 = "574614b9a4d9f72ab202877a7ad6a1f4bf819dd1d27b9d42dfe8cd429fcebdd5",
        sizeBytes = 213_319_296,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.PARAKEET_CPP,
        languages = listOf("bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it", "lv", "lt", "mt", "pl", "pt", "ro", "sk", "sl", "es", "sv", "ru", "uk"),
    ),
    CatalogModel(
        id = "parakeet-v3", name = "Parakeet 0.6B v3", by = "NVIDIA",
        file = "tdt-0.6b-v3-q8_0.gguf", ramMb = PARAKEET_JA_RAM_MB, // the same size as Parakeet Japanese, whose figure was measured; this one was not
        summary = "The full-size original of Parakeet Redux: 25 European languages, validated by NVIDIA",
        about = "NVIDIA's Parakeet TDT 0.6B v3, the model Parakeet Redux was made from, at full 8-bit " +
            "precision: 941 MB for the same 25 European languages, checked against NVIDIA's own runtime. " +
            "It is what to reach for when a Redux transcript looks doubtful and the phone has the room.",
        credit = "Parakeet TDT 0.6B v3 by NVIDIA, CC BY 4.0; converted for parakeet.cpp by mudler.",
        url = "$HF/mudler/parakeet-cpp-gguf/resolve/main/tdt-0.6b-v3-q8_0.gguf",
        sha256 = "4d69a4a6683f4f2d952bad794c1357ca6eb628027695b4699c5a9ad4cd07d757",
        sizeBytes = 940_663_680,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.PARAKEET_CPP,
        languages = listOf("bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it", "lv", "lt", "mt", "pl", "pt", "ro", "sk", "sl", "es", "sv", "ru", "uk"),
        shelf = true,
    ),
    CatalogModel(
        id = "parakeet-ultra", name = "Parakeet Ultra", by = "Moondream",
        file = "ultra-q8_0.gguf", ramMb = PARAKEET_JA_RAM_MB, // as above: not measured itself
        summary = "Moondream's full-precision retrain of Parakeet v3: a little more accurate, same 942 MB",
        about = "Parakeet v3 trained further by Moondream at full precision, with a voice-activity head. " +
            "On handy-computer's verified figures it edges the original in English and Portuguese. Not " +
            "checked against NVIDIA's runtime. Parakeet Redux is this model with its encoder squeezed to 213 MB.",
        credit = "Parakeet Ultra by Moondream, from Parakeet TDT 0.6B v3 by NVIDIA, CC BY 4.0; converted for parakeet.cpp by mudler.",
        url = "$HF/mudler/parakeet-cpp-gguf/resolve/main/ultra-q8_0.gguf",
        sha256 = "c2fb452a9df468a141012b01c8c168a25ce93f710897c7de6e353c6cc250986a",
        sizeBytes = 941_517_728,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.PARAKEET_CPP,
        languages = listOf("bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it", "lv", "lt", "mt", "pl", "pt", "ro", "sk", "sl", "es", "sv", "ru", "uk"),
        shelf = true,
    ),
    CatalogModel(
        id = "whisper-small", name = "Whisper Small", by = "OpenAI",
        file = "ggml-small-q5_1.bin", ramMb = 600,
        summary = "99 languages; slow, and the models above hear every language they share with it better",
        about = "Understands 99 languages and can translate speech into English. It is the slowest model " +
            "here and makes more mistakes than Cohere Nano or Parakeet in every language they share, so it " +
            "is kept for the languages none of them have.",
        credit = "Whisper by OpenAI, MIT license, converted for whisper.cpp.",
        url = "$HF/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin",
        sha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb",
        sizeBytes = 190_085_487,
        translates = true,
        shelf = true,
    ),
    CatalogModel(
        id = "plamo-3-translate-2b", name = "PLaMo 3 Translate 2B", by = "Preferred Networks",
        file = "plamo-3-translate-2b-Q4_0.gguf", ramMb = PLAMO_2B_RAM_MB,
        summary = "Japanese \u21c4 English, the best here; about a second a sentence",
        about = "A language model made for translating between Japanese and English, by Preferred " +
            "Networks in Tokyo. In our test of 40 spoken travel sentences it got every one right, kept " +
            "place names, allergies and prices exact, and wrote polite Japanese; a sentence took about a " +
            "second on a 2022 phone. It is offered under the PLaMo Community License, free for personal " +
            "use; the download is from Preferred Networks, not from us.",
        credit = "PLaMo 3 Translate 2B by Preferred Networks, Inc., PLaMo Community License.",
        url = "$HF/pfnet/plamo-3-translate-2b-GGUF/resolve/main/plamo-3-translate-2b-Q4_0.gguf",
        sha256 = "429b7934c88332262b4cca9fd5de36eb02e00f42dcd08ceb511a23e7ee4abafb",
        sizeBytes = 1_698_577_120,
        note = "Needs a phone from about 2019 or newer, with 6 GB of memory or more.",
        engine = ModelEngine.LLAMA_CPP,
        translator = true,
        recommended = true,
    ),
    CatalogModel(
        id = "plamo-3-translate-0.8b", name = "PLaMo 3 Translate 0.8B", by = "Preferred Networks",
        file = "plamo-3-translate-0.8b-Q4_0.gguf", ramMb = PLAMO_08B_RAM_MB,
        summary = "Japanese \u21c4 English, light and quick; a third of a second a sentence",
        about = "The small sister of PLaMo 3 Translate 2B, for phones with less room. In our test of 40 " +
            "spoken travel sentences it got 39 right, one set of directions garbled, at a third of a " +
            "second a sentence on a 2022 phone. Offered under the PLaMo Community License, free for " +
            "personal use; the download is from Preferred Networks, not from us.",
        credit = "PLaMo 3 Translate 0.8B by Preferred Networks, Inc., PLaMo Community License.",
        url = "$HF/pfnet/plamo-3-translate-0.8b-GGUF/resolve/main/plamo-3-translate-0.8b-Q4_0.gguf",
        sha256 = "33deed2822f799de4d15bb03bea1ac40efa7d663d9239ee54cc7f65f5ab92917",
        sizeBytes = 547_543_232,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.LLAMA_CPP,
        translator = true,
    ),
    CatalogModel(
        id = "hy-mt3-1.8b", name = "Hy-MT3 1.8B", by = "Tencent",
        file = "Hy-MT3-1.8B-Q4_K_M.gguf", ramMb = HYMT3_RAM_MB,
        summary = "Translates between 102 languages; quick and light",
        // measured in the translator pass of 2026-12-26 (kaiboard-out/bench/translator-pass-2026-12-26)
        about = "Tencent's small translation model, built for nothing else: 102 languages, Portuguese, Spanish, " +
            "French, German, Italian and Slovenian among them. On 40 Portuguese travel sentences it got 36 " +
            "right, the same as Qwen3 4B, in 1.5 s a sentence on a 2022 phone against Qwen's 9, and in " +
            "half the memory. It writes Brazilian Portuguese unless asked otherwise. For Japanese, PLaMo 3 " +
            "Translate was better (40 of 40 against 36) and keeps that pair.",
        credit = "Hy-MT3 by Tencent, Apache 2.0, converted to GGUF by Tencent.",
        url = "$HF/tencent/Hy-MT3-1.8B-GGUF/resolve/main/Hy-MT3-1.8B-Q4_K_M.gguf",
        sha256 = "bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942",
        sizeBytes = 1_348_432_160,
        note = "Needs a phone from about 2019 or newer.",
        engine = ModelEngine.LLAMA_CPP,
        translator = true,
    ),
    CatalogModel(
        id = "qwen3-4b", name = "Qwen3 4B Instruct", by = "Alibaba Qwen",
        file = "Qwen3-4B-Instruct-2507-Q4_K_M.gguf", ramMb = QWEN3_4B_RAM_MB,
        summary = "Any language pair; slower, and weaker in Japanese",
        about = "A general small language model that translates between many languages, so any speech " +
            "model here can write in another language. In our Japanese test it got about three sentences " +
            "in four right and took five seconds each on a 2022 phone; PLaMo 3 Translate is the better " +
            "choice for Japanese. Needs a roomy phone.",
        credit = "Qwen3-4B-Instruct-2507 by Alibaba Cloud, Apache 2.0, quantized by Unsloth.",
        url = "$HF/unsloth/Qwen3-4B-Instruct-2507-GGUF/resolve/main/Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
        sha256 = "3605803b982cb64aead44f6c1b2ae36e3acdb41d8e46c8a94c6533bc4c67e597",
        sizeBytes = 2_497_281_120,
        note = "Needs a phone from about 2019 or newer, with 8 GB of memory or more.",
        engine = ModelEngine.LLAMA_CPP,
        translator = true,
    ),
    CatalogModel(
        id = "canary-1b", name = "Canary 1B", by = "NVIDIA",
        file = "canary-1b-v2-Q4_K_M.gguf", ramMb = CANARY_RAM_MB,
        summary = "Translates speech between 25 European languages (beta)",
        about = "Listens in 25 European languages, including Polish and Portuguese, and can translate " +
            "what it hears into another: set Translate to, below. Slower than the others, about " +
            "1.6 seconds for a sentence on a mid-range phone, and it needs a roomy phone.",
        credit = "Canary-1B-v2 by NVIDIA, CC BY 4.0, converted for transcribe.cpp by handy-computer.",
        url = "$HF/handy-computer/canary-1b-v2-gguf/resolve/main/canary-1b-v2-Q4_K_M.gguf",
        sha256 = "49e0a67e219bec95a254c2348460b6350e75a7ac6f93a131e48244b4c7cb53b9",
        sizeBytes = 735_476_448,
        engine = ModelEngine.TRANSCRIBE_CPP,
        translates = true,
    ),
)

fun catalogFor(fileName: String): CatalogModel? = CATALOG.firstOrNull { it.file == fileName }

/** "~250 MB RAM", "~1 GB RAM" */
fun ramLabel(mb: Int): String =
    if (mb >= 1000) "~${(mb / 100) / 10.0} GB RAM".replace(".0 GB", " GB") else "~$mb MB RAM"

/** "190 MB": download sizes use decimal megabytes, the way download pages do. */
fun downloadSizeLabel(bytes: Long): String =
    if (bytes >= 1_000_000_000) "%.1f GB".format(java.util.Locale.ROOT, bytes / 1_000_000_000.0) else "${(bytes + 500_000) / 1_000_000} MB"
