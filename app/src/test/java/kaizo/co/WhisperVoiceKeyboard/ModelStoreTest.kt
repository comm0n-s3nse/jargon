package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.models.ModelFormat
import kaizo.co.WhisperVoiceKeyboard.models.detectFormat
import kaizo.co.WhisperVoiceKeyboard.models.isEnglishOnly
import kaizo.co.WhisperVoiceKeyboard.models.labelFor
import kaizo.co.WhisperVoiceKeyboard.models.languageFor
import kaizo.co.WhisperVoiceKeyboard.models.safeModelFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
}
