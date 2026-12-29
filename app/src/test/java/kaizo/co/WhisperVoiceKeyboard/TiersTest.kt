package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.models.CATALOG
import kaizo.co.WhisperVoiceKeyboard.models.PAIR_EN_JA
import kaizo.co.WhisperVoiceKeyboard.models.TIERS
import kaizo.co.WhisperVoiceKeyboard.models.TierFit
import kaizo.co.WhisperVoiceKeyboard.models.fitOn
import kaizo.co.WhisperVoiceKeyboard.models.interpreterSet
import kaizo.co.WhisperVoiceKeyboard.models.recommendedOn
import kaizo.co.WhisperVoiceKeyboard.models.recommendedTier
import kaizo.co.WhisperVoiceKeyboard.models.soldGb
import kaizo.co.WhisperVoiceKeyboard.models.pairLabel
import kaizo.co.WhisperVoiceKeyboard.models.parts
import kaizo.co.WhisperVoiceKeyboard.models.tierFor
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import kaizo.co.WhisperVoiceKeyboard.models.bestSetFor
import org.junit.Test

class TiersTest {
    @Test
    fun eachTierIsAHearingModelAndATranslatorFromTheCatalog() {
        assertEquals(listOf("en-ja-light", "en-ja-mid", "en-ja-high"), TIERS.take(3).map { it.id }) // the Japanese sets lead, lightest first
        for (t in TIERS) {
            val (ears, words) = t.parts
            assertFalse("${t.id} hears with a speech model", ears.translator)
            assertTrue("${t.id} translates with a text model", words.translator)
            assertTrue("${t.id} is a pair", TranslateSetting.parse(t.pair) is TranslateSetting.Between)
            assertTrue(t.ramMb > 0)
            assertTrue("${t.id} needs more memory than either part alone", t.ramMb > ears.ramMb && t.ramMb > words.ramMb)
        }
        // the Japanese tiers share the ears and differ in the translator, the bigger one last
        val ja = TIERS.filter { it.pair == PAIR_EN_JA }
        assertEquals(listOf("kirinki-global", "cohere-transcribe-nano", "cohere-transcribe-nano"), ja.map { it.hearing })
        assertEquals(listOf("plamo-3-translate-0.8b", "plamo-3-translate-0.8b", "plamo-3-translate-2b"), ja.map { it.translator })
        assertEquals("English \u21c4 Japanese", pairLabel(PAIR_EN_JA))
    }

    @Test
    fun aPhoneIsSteeredToTheSetThatSitsComfortablyOnIt() {
        val mid = TIERS.first { it.id == "en-ja-mid" }
        val high = TIERS.first { it.id == "en-ja-high" }
        for (t in TIERS) assertTrue("${t.id} is comfortable only above its least", t.fineGb > t.minGb)
        assertEquals(TierFit.TIGHT, mid.fitOn(4))
        assertEquals(TierFit.SMALL, high.fitOn(4))
        assertEquals(TierFit.FINE, mid.fitOn(6))
        assertEquals(TierFit.SMALL, high.fitOn(6))
        assertEquals(TierFit.FINE, mid.fitOn(8))
        assertEquals(TierFit.TIGHT, high.fitOn(8)) // an 8 GB phone is steered to the lighter set
        assertEquals(TierFit.FINE, high.fitOn(12))
        assertEquals(TierFit.FINE, high.fitOn(16))
        assertEquals("en-ja-light", recommendedTier(PAIR_EN_JA, 4)?.id) // the Light set is comfortable from 4 GB; Mid from 6
        assertEquals("en-ja-light", recommendedTier(PAIR_EN_JA, 2)?.id) // the lightest when none is comfortable
        assertEquals("en-ja-mid", recommendedTier(PAIR_EN_JA, 6)?.id)
        assertEquals("en-ja-mid", recommendedTier(PAIR_EN_JA, 8)?.id)
        assertEquals("en-ja-high", recommendedTier(PAIR_EN_JA, 12)?.id)
        assertEquals("en-ja-high", recommendedTier(PAIR_EN_JA, 16)?.id)
        assertEquals("en-pt-hymt", recommendedTier("pair:en:pt", 16)?.id) // one set, so it is the steer at any size
        assertNull(recommendedTier("pair:en:xx", 16))
        // a translator's "Recommended" badge follows the set the phone is steered to
        val big = CATALOG.first { it.id == "plamo-3-translate-2b" }
        val little = CATALOG.first { it.id == "plamo-3-translate-0.8b" }
        assertTrue(big.recommended)
        assertFalse(big.recommendedOn(8))
        assertTrue(little.recommendedOn(8))
        assertTrue(big.recommendedOn(12))
        assertFalse(little.recommendedOn(12))
        // speech models: Kirinki Global is the pick below 6 GB (since 2026-12-29; Redux before it), Cohere Nano from 6 GB up, never both
        val canary = CATALOG.first { it.id == "kirinki-global" }
        val nano = CATALOG.first { it.id == "cohere-transcribe-nano" }
        assertTrue(canary.recommendedOn(4))
        assertFalse(nano.recommendedOn(4))
        assertFalse(canary.recommendedOn(6))
        assertTrue(nano.recommendedOn(6))
        assertFalse(canary.recommendedOn(16))
        assertTrue(nano.recommendedOn(16))
        // a chip without the 8-bit dot-product instructions (no asimddp, roughly pre-2019): the GGUF
        // engines cannot run there, so Whisper Tiny is the pick and nothing else is, whatever the memory
        val tiny = CATALOG.first { it.id == "whisper-tiny" }
        assertFalse(tiny.recommendedOn(8))
        assertTrue(tiny.recommendedOn(8, gguf = false))
        assertTrue(tiny.recommendedOn(2, gguf = false))
        assertFalse(nano.recommendedOn(8, gguf = false))
        assertFalse(canary.recommendedOn(4, gguf = false))
        assertFalse(little.recommendedOn(8, gguf = false))
        // Canary 180M, the pick before the street-speech shootout of 2026-12-25, is on the shelf; Redux stays listed, unlabelled
        assertFalse(CATALOG.first { it.id == "canary-180m" }.recommended)
        assertFalse(CATALOG.first { it.id == "parakeet-redux" }.recommended)
        assertFalse(CATALOG.first { it.id == "parakeet-redux" }.shelf)
        // memory as sold from what Android reports: the kernel and modem keep a share first
        assertEquals(8, soldGb(7_459_584L * 1024)) // the ThinkPhone, 8 GB
        assertEquals(6, soldGb(5_700_000L * 1024))
        assertEquals(12, soldGb(11_300_000L * 1024)) // 10.8 GiB reported: a 12 GB phone, not an 11 GB one
        assertEquals(16, soldGb(15_200_000L * 1024))
        assertEquals(4, soldGb(3_600_000L * 1024))
        assertEquals(3, soldGb(2_900_000L * 1024))
        assertEquals(8, soldGb(8L shl 30)) // exactly 8 GiB stays 8
        assertEquals(47, soldGb(93L shl 29)) // 46.5 GiB, past the list: the next GiB
    }

    @Test
    fun theInterpreterUsesItsChosenSetWhenComplete_elseTheFirstCompleteOne() {
        val nano = CATALOG.first { it.id == "cohere-transcribe-nano" }.file
        val small = CATALOG.first { it.id == "plamo-3-translate-0.8b" }.file
        val big = CATALOG.first { it.id == "plamo-3-translate-2b" }.file
        assertNull(interpreterSet("en-ja-high", setOf(nano))) // a translator is missing: no set at all
        assertNull(interpreterSet(null, setOf(small, big))) // the speech model is missing
        assertEquals("en-ja-mid", interpreterSet(null, setOf(nano, small))?.id) // nothing chosen: the first complete set
        assertEquals("en-ja-mid", interpreterSet("en-ja-high", setOf(nano, small))?.id) // the chosen one is incomplete
        assertEquals("en-ja-high", interpreterSet("en-ja-high", setOf(nano, small, big))?.id)
        assertEquals("en-ja-mid", interpreterSet("en-ja-mid", setOf(nano, small, big))?.id)
        assertEquals("en-ja-mid", interpreterSet("no-such-set", setOf(nano, small, big))?.id)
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

    @Test
    fun theNewPairsAreCompleteOnlyWithAllTheirParts() {
        val nano = "cohere-transcribe-2.0-nano-Q8_0.gguf"
        val qwen = "Hy-MT3-1.8B-Q4_K_M.gguf" // the pairs' translator since the pass of 2026-12-26
        val redux = "redux-packed.gguf"
        val detector = "lang-id-voxlingua107-ecapa-Q8_0.gguf"
        // Portuguese: Nano hears, the words tell the two Latin-script sides apart, Qwen3 writes
        assertNotNull(bestSetFor("pair:en:pt", setOf(nano, qwen), 12))
        assertNull(bestSetFor("pair:en:pt", setOf(nano), 12))
        // Slovene: Redux hears; no detector is required, the words decide here too
        assertNotNull(bestSetFor("pair:en:sl", setOf(redux, qwen), 12))
        assertNull(bestSetFor("pair:en:sl", setOf(redux, detector), 12))
        assertNull(bestSetFor("pair:en:sl", setOf(redux, qwen), 12)!!.detector)
        // six pairs beside Japanese, one set each, all on Hy-MT3
        val pairs = TIERS.map { it.pair }.distinct()
        assertEquals(7, pairs.size)
        for (p in listOf("pt", "es", "fr", "de", "it", "sl")) assertTrue(TIERS.any { it.pair == "pair:en:$p" && it.translator == "hy-mt3-1.8b" })
    }
}
