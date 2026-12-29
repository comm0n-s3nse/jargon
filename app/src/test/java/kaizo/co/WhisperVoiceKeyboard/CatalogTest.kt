package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.models.CATALOG
import kaizo.co.WhisperVoiceKeyboard.models.ModelEngine
import kaizo.co.WhisperVoiceKeyboard.models.catalogFor
import kaizo.co.WhisperVoiceKeyboard.models.copyWithSha256
import kaizo.co.WhisperVoiceKeyboard.models.downloadSizeLabel
import kaizo.co.WhisperVoiceKeyboard.models.ramLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class CatalogTest {
    @Test
    fun idsAndFileNamesAreUnique() {
        assertEquals(CATALOG.size, CATALOG.map { it.id }.toSet().size)
        assertEquals(CATALOG.size, CATALOG.map { it.file }.toSet().size)
    }

    @Test
    fun everyDownloadIsHttpsWithAPinnedChecksumAndSize() {
        val downloads = CATALOG.filter { it.downloadable }
        assertTrue(downloads.isNotEmpty())
        for (m in downloads) {
            val url = m.url!!
            assertTrue("${m.name} must use https", url.startsWith("https://"))
            assertTrue("${m.name} needs a 64-hex SHA-256", Regex("[0-9a-f]{64}").matches(m.sha256.orEmpty()))
            assertTrue("${m.name} needs a size", m.sizeBytes > 0)
            // the file itself, or a zip the file travels inside (Kirinki's bundles); the checksum is the file's either way
            assertTrue("${m.name} URL should end in its file name or be a zip", url.endsWith(m.file) || url.endsWith(".zip"))
            if (url.endsWith(".zip")) assertTrue("${m.name} zip must hold a .kbin", m.file.endsWith(".kbin"))
        }
    }

    @Test
    fun everyModelCanBeDownloadedAndOneIsBuiltIn() {
        // the built-in one is also downloadable: a copy that ships without it (F-Droid) gets it that way
        assertTrue(CATALOG.all { it.downloadable && it.sha256 != null && it.sizeBytes > 0 })
        assertEquals(1, CATALOG.count { it.builtIn })
        assertTrue(CATALOG.first { it.hidden }.file == kaizo.co.WhisperVoiceKeyboard.models.LANG_ID_FILE)
    }

    @Test
    fun eachModelNamesTheEngineThatRunsIt() {
        assertEquals(ModelEngine.WHISPER_CPP, CATALOG.first { it.id == "whisper-tiny" }.engine)
        // the shelf: kept but not featured, never recommended, never the welcome's pick
        for (id in listOf("whisper-small", "fluid-speech-mini", "parakeet-ja", "parakeet-v3", "parakeet-ultra", "canary-180m")) {
            val m = CATALOG.first { it.id == id }
            assertTrue("$id is on the shelf", m.shelf)
            assertFalse("$id is not recommended", m.recommended)
        }
        assertEquals(ModelEngine.PARAKEET_CPP, CATALOG.first { it.id == "parakeet-v3" }.engine)
        assertEquals(ModelEngine.PARAKEET_CPP, CATALOG.first { it.id == "fluid-speech-mini" }.engine)
        assertEquals(ModelEngine.PARAKEET_CPP, CATALOG.first { it.id == "parakeet-ja" }.engine)
        assertEquals(ModelEngine.TRANSCRIBE_CPP, CATALOG.first { it.id == "cohere-transcribe-nano" }.engine)
        assertEquals(ModelEngine.LLAMA_CPP, CATALOG.first { it.id == "qwen3-4b" }.engine)
        // the translators are the only text models, PLaMo first, and no text model poses as a speech model
        assertEquals(listOf("plamo-3-translate-2b", "plamo-3-translate-0.8b", "hy-mt3-1.8b", "qwen3-4b"), CATALOG.filter { it.translator }.map { it.id })
        assertEquals(listOf("plamo-3-translate-2b"), CATALOG.filter { it.translator && it.recommended }.map { it.id })
        for (m in CATALOG) assertEquals(m.translator, m.engine == ModelEngine.LLAMA_CPP)
        assertEquals(listOf("ja"), CATALOG.first { it.id == "parakeet-ja" }.languages)
        assertEquals(ModelEngine.TRANSCRIBE_CPP, CATALOG.first { it.id == "canary-1b" }.engine)
        val redux = CATALOG.first { it.id == "parakeet-redux" }
        assertEquals(ModelEngine.PARAKEET_CPP, redux.engine)
        assertTrue(redux.languages.containsAll(listOf("en", "pt", "sl")))
        assertFalse(redux.languages.contains("ja"))
        // a .bin is whisper.cpp's and a .gguf never is
        for (m in CATALOG) assertEquals(m.file.endsWith(".bin"), m.engine == ModelEngine.WHISPER_CPP)
    }

    @Test
    fun aModelAddedByHandIsRecognizedByItsFileName() {
        assertEquals("Whisper Small", catalogFor("ggml-small-q5_1.bin")?.name)
        assertEquals("Fluid Speech Mini", catalogFor("fluid-speech-mini-q2k-q4k.gguf")?.name)
        assertNotNull(catalogFor("ggml-tiny.en-q8_0.bin"))
        assertNull(catalogFor("ggml-base-q5_1.bin"))
    }

    @Test
    fun ramAndSizeLabels() {
        assertEquals("~250 MB RAM", ramLabel(250))
        assertEquals("~1 GB RAM", ramLabel(1000))
        assertEquals("~1.5 GB RAM", ramLabel(1500))
        assertEquals("347 MB", downloadSizeLabel(347_357_184))
        assertEquals("190 MB", downloadSizeLabel(190_085_487))
        assertEquals("1.7 GB", downloadSizeLabel(1_698_577_120)) // a gigabyte and up reads in GB
        assertEquals("2.5 GB", downloadSizeLabel(2_497_281_120))
        assertEquals("999 MB", downloadSizeLabel(999_400_000))
    }

    @Test
    fun sha256OfKnownInput() {
        val out = ByteArrayOutputStream()
        val sha = copyWithSha256(ByteArrayInputStream("abc".toByteArray()), out)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha)
        assertEquals("abc", out.toString())
    }

    @Test
    fun checksumCoversDataLargerThanOneBufferAndReportsProgress() {
        val data = ByteArray(3 * (1 shl 20) + 123) { (it % 251).toByte() }
        val seen = mutableListOf<Long>()
        val out = ByteArrayOutputStream()
        val sha = copyWithSha256(ByteArrayInputStream(data), out) { seen += it }
        val expected = java.security.MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, sha)
        assertEquals(data.size, out.size())
        assertEquals(data.size.toLong(), seen.last())
        assertTrue(seen.zipWithNext().all { (a, b) -> b > a })
    }
}
