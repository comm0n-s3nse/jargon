package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.models.CATALOG
import kaizo.co.WhisperVoiceKeyboard.models.PAIR_EN_JA
import kaizo.co.WhisperVoiceKeyboard.models.TIERS
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import kaizo.co.WhisperVoiceKeyboard.models.parts
import kaizo.co.WhisperVoiceKeyboard.models.tierFor
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TiersTest {
    @Test
    fun eachTierIsAHearingModelAndATranslatorFromTheCatalog() {
        assertEquals(listOf("en-ja-mid", "en-ja-high"), TIERS.map { it.id })
        for (t in TIERS) {
            val (ears, words) = t.parts
            assertFalse("${t.id} hears with a speech model", ears.translator)
            assertTrue("${t.id} translates with a text model", words.translator)
            assertTrue("${t.id} is a pair", TranslateSetting.parse(t.pair) is TranslateSetting.Between)
            assertTrue(t.ramMb > 0)
            assertTrue("${t.id} needs more memory than either part alone", t.ramMb > ears.ramMb && t.ramMb > words.ramMb)
        }
        // the Japanese tiers share the ears and differ in the translator, the bigger one last
        assertEquals(1, TIERS.map { it.hearing }.distinct().size)
        assertEquals(listOf("plamo-3-translate-0.8b", "plamo-3-translate-2b"), TIERS.map { it.translator })
        assertEquals("English \u21c4 Japanese", pairLabel(PAIR_EN_JA))
    }

    @Test
    fun theTierIsRecognizedFromTheThreeChoicesTogether() {
        val nano = CATALOG.first { it.id == "cohere-transcribe-nano" }.file
        val small = CATALOG.first { it.id == "plamo-3-translate-0.8b" }.file
        assertEquals("en-ja-mid", tierFor(nano, small, PAIR_EN_JA)?.id)
        assertEquals("en-ja-high", tierFor(nano, CATALOG.first { it.id == "plamo-3-translate-2b" }.file, PAIR_EN_JA)?.id)
        // the same models without the pair, or the pair with other ears, is not a set
        assertNull(tierFor(nano, small, ""))
        assertNull(tierFor(nano, small, "pt"))
        assertNull(tierFor("tdt_ctc-0.6b-ja-q8_0.gguf", small, PAIR_EN_JA))
        assertNull(tierFor(nano, null, PAIR_EN_JA))
    }
}
