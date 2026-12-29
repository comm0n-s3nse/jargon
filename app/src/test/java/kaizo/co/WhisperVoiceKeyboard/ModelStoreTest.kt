package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.models.ModelFormat
import kaizo.co.WhisperVoiceKeyboard.models.detectFormat
import kaizo.co.WhisperVoiceKeyboard.models.isEnglishOnly
import kaizo.co.WhisperVoiceKeyboard.models.labelFor
import kaizo.co.WhisperVoiceKeyboard.models.languageFor
import kaizo.co.WhisperVoiceKeyboard.models.hears
import kaizo.co.WhisperVoiceKeyboard.models.hearsAll
import kaizo.co.WhisperVoiceKeyboard.models.secondEarsFor
import kaizo.co.WhisperVoiceKeyboard.models.safeModelFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kaizo.co.WhisperVoiceKeyboard.models.engineFor
import kaizo.co.WhisperVoiceKeyboard.models.ModelEngine
import kaizo.co.WhisperVoiceKeyboard.models.withExtensionFor
import kaizo.co.WhisperVoiceKeyboard.models.languagesOf
import org.junit.Test

class ModelStoreTest {
    @Test
    fun everyListedLanguageIsOfferedByName() {
        val canary = kaizo.co.WhisperVoiceKeyboard.models.ModelEntry(
            "file:c.gguf", "c.gguf", 1, builtIn = false, arch = "canary", languages = listOf("sl", "en", "pt")
        )
        val offered = kaizo.co.WhisperVoiceKeyboard.models.languagesFor(canary)
        assertEquals(listOf("en" to "English", "pt" to "Portuguese", "sl" to "Slovenian"), offered)
        assertEquals("Slovenian", kaizo.co.WhisperVoiceKeyboard.models.languageName("sl"))
        // a file that lists nothing gets the short list, auto-detect first
        assertEquals("auto", kaizo.co.WhisperVoiceKeyboard.models.languagesFor(null).first().first)
    }

    @Test
    fun recognizesWhisperGgmlGgufAndNeither() {
        assertEquals(ModelFormat.WHISPER_GGML, detectFormat(byteArrayOf(0x6c, 0x6d, 0x67, 0x67, 1, 2)))
        assertEquals(ModelFormat.GGUF, detectFormat("GGUF".toByteArray()))
        assertEquals(ModelFormat.UNKNOWN, detectFormat("PK\u0003\u0004".toByteArray()))
        assertEquals(ModelFormat.UNKNOWN, detectFormat(byteArrayOf(0x6c, 0x6d)))
    }

    @Test
    fun fileNamesCannotEscapeTheModelFolder() {
        assertEquals("passwd.bin", safeModelFileName("../../etc/passwd"))
        assertEquals("ggml-base-q5_1.bin", safeModelFileName("ggml-base-q5_1.bin"))
        assertEquals("my_model_v2.bin", safeModelFileName("my model v2"))
        assertEquals("model.bin", safeModelFileName(null))
        assertEquals("model.bin", safeModelFileName("...."))
    }

    @Test
    fun labelsDropTheBoilerplate() {
        assertEquals("small-q5_1", labelFor("ggml-small-q5_1.bin"))
        assertEquals("tiny.en", labelFor("ggml-tiny.en.bin"))
    }

    @Test
    fun spotsEnglishOnlyModels() {
        assertTrue(isEnglishOnly("ggml-tiny.en.bin"))
        assertTrue(isEnglishOnly("ggml-small.en-q5_1.bin"))
        assertFalse(isEnglishOnly("ggml-tiny.bin"))
        assertFalse(isEnglishOnly("ggml-base-q5_1.bin"))
        assertFalse(isEnglishOnly("ggml-large-v3-turbo.bin"))
    }

    @Test
    fun englishOnlyModelsIgnoreTheLanguageSetting() {
        assertEquals("en", languageFor("ggml-tiny.en.bin", "pt"))
        assertEquals("pt", languageFor("ggml-base-q5_1.bin", "pt"))
        assertEquals("auto", languageFor("ggml-tiny.bin", "auto"))
    }

    @Test
    fun aModelOfOneLanguageIsAlwaysAskedForIt() {
        val ja = kaizo.co.WhisperVoiceKeyboard.models.ModelEntry(
            "file:ja.gguf", "ja.gguf", 1, builtIn = false,
            engine = kaizo.co.WhisperVoiceKeyboard.models.ModelEngine.PARAKEET_CPP, languages = listOf("ja")
        )
        assertEquals("ja", languageFor(ja, "en"))
        assertEquals("ja", languageFor(ja, "auto"))
        // several listed languages: the setting still chooses
        assertEquals("de", languageFor(ja.copy(languages = listOf("en", "de")), "de"))
        // nothing listed: the file name rule as before
        val tiny = kaizo.co.WhisperVoiceKeyboard.models.ModelEntry("asset:ggml-tiny.en-q8_0.bin", "ggml-tiny.en-q8_0.bin", 1, builtIn = true)
        assertEquals("en", languageFor(tiny, "pt"))
    }

    @Test
    fun aPairBorrowsEarsForTheSideTheModelDoesNotHear() {
        val m = kaizo.co.WhisperVoiceKeyboard.models.ModelEngine.PARAKEET_CPP
        val t = kaizo.co.WhisperVoiceKeyboard.models.ModelEngine.TRANSCRIBE_CPP
        fun entry(id: String, size: Long, engine: kaizo.co.WhisperVoiceKeyboard.models.ModelEngine = kaizo.co.WhisperVoiceKeyboard.models.ModelEngine.WHISPER_CPP, langs: List<String> = emptyList(), builtIn: Boolean = false) =
            kaizo.co.WhisperVoiceKeyboard.models.ModelEntry("x:$id", id, size, builtIn = builtIn, engine = engine, languages = langs)
        val tinyEn = entry("ggml-tiny.en-q8_0.bin", 44_000_000, builtIn = true)
        val small = entry("ggml-small-q5_1.bin", 190_000_000)
        val ja = entry("tdt_ctc-0.6b-ja-q8_0.gguf", 927_000_000, m, listOf("ja"))
        val granite = entry("granite.gguf", 2_559_000_000, t, listOf("en", "fr", "de", "es", "pt", "ja"))
        val canary = entry("canary.gguf", 218_000_000, t, listOf("en", "de", "es", "fr"))
        val ptOnly = entry("pt.gguf", 300_000_000, t, listOf("pt"))
        val qwen = entry("qwen.gguf", 2_497_000_000, kaizo.co.WhisperVoiceKeyboard.models.ModelEngine.LLAMA_CPP)
        val all = listOf(tinyEn, small, ja, granite, canary, ptOnly, qwen)
        val pair = listOf("en", "ja")
        assertTrue(tinyEn.hears("en")); assertFalse(tinyEn.hears("ja"))
        assertTrue(small.hears("ja")); assertFalse(ja.hears("en")); assertTrue(granite.hears("ja"))
        // one set of ears for the whole pair: a file that lists both sides, or Whisper's any-language files
        assertTrue(granite.hearsAll(pair)); assertTrue(small.hearsAll(pair))
        assertFalse(ja.hearsAll(pair)); assertFalse(tinyEn.hearsAll(pair)); assertFalse(ptOnly.hearsAll(pair))
        // Parakeet Japanese borrows the smallest English-only ears, not multilingual Whisper or Granite
        assertEquals(tinyEn.id, secondEarsFor(ja, pair, all)?.id)
        // Whisper Tiny (English) borrows the one-language Japanese model over Granite's six
        assertEquals(ja.id, secondEarsFor(tinyEn, pair, all)?.id)
        assertEquals(ja.id, secondEarsFor(canary, pair, all)?.id)
        // a model that hears both sides needs nothing; one that hears neither gets nothing
        assertNull(secondEarsFor(granite, pair, all))
        assertNull(secondEarsFor(small, pair, all))
        assertNull(secondEarsFor(ptOnly, pair, all))
        // the translator is never ears
        assertNull(secondEarsFor(ja, pair, listOf(ja, qwen)))
    }

    @Test
    fun theCatalogFillsInLanguagesAFileDoesNotName() {
        val bare = kaizo.co.WhisperVoiceKeyboard.models.GgufInfo("parakeet", isParakeetCpp = true, license = null)
        assertEquals(listOf("ja"), kaizo.co.WhisperVoiceKeyboard.models.languagesOf("tdt_ctc-0.6b-ja-q8_0.gguf", bare))
        assertEquals(listOf("en", "de"), kaizo.co.WhisperVoiceKeyboard.models.languagesOf("tdt_ctc-0.6b-ja-q8_0.gguf", bare.copy(languages = listOf("en", "de"))))
        assertEquals(emptyList<String>(), kaizo.co.WhisperVoiceKeyboard.models.languagesOf("unknown.gguf", bare))
    }
}

class CpuFeaturesTest {
    private val thinkPhone = """
        processor : 0
        BogoMIPS  : 38.40
        Features  : fp asimd evtstrm aes pmull sha1 sha2 crc32 atomics fphp asimdhp cpuid asimdrdm asimddp i8mm bti
        CPU implementer : 0x41
    """.trimIndent()

    @Test
    fun readsTheFeatureList() {
        val features = kaizo.co.WhisperVoiceKeyboard.models.parseCpuFeatures(thinkPhone)
        assertTrue("asimddp" in features)
        assertTrue("i8mm" in features)
        assertFalse("sve" in features)
    }

    @Test
    fun anOldPhoneWithoutDotProductHasNone() {
        val old = "Features : fp asimd evtstrm aes pmull sha1 sha2 crc32 cpuid"
        assertFalse("asimddp" in kaizo.co.WhisperVoiceKeyboard.models.parseCpuFeatures(old))
    }

    @Test
    fun missingOrUnreadableInfoIsEmptyNotACrash() {
        assertTrue(kaizo.co.WhisperVoiceKeyboard.models.parseCpuFeatures("").isEmpty())
        assertTrue(kaizo.co.WhisperVoiceKeyboard.models.parseCpuFeatures("processor : 0").isEmpty())
    }

    @Test
    fun aKirinkiFileIsItsOwnFormatAndEngine() {
        assertEquals(ModelFormat.KBIN, detectFormat("KBIN\u0001\u0000".toByteArray(Charsets.ISO_8859_1)))
        assertEquals(ModelEngine.KIRINKI, engineFor("kirinki-global-v1.kbin", null))
        assertEquals("kirinki-global-v1", labelFor("kirinki-global-v1.kbin"))
        assertEquals("model.kbin", withExtensionFor("model.bin", ModelFormat.KBIN))
        assertEquals(listOf("en", "es", "fr", "de", "it", "pt", "pl", "zh", "ja", "ko", "ar", "vi"), languagesOf("kirinki-global-v1.kbin", null))
    }
}
