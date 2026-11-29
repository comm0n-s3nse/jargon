package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import kaizo.co.WhisperVoiceKeyboard.translate.Translator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatorTest {
    @Test
    fun theSettingParsesToOffOneLanguageOrAPair() {
        assertEquals(TranslateSetting.Off, TranslateSetting.parse(null))
        assertEquals(TranslateSetting.Off, TranslateSetting.parse(""))
        assertEquals(TranslateSetting.Into("ja"), TranslateSetting.parse("ja"))
        assertEquals(TranslateSetting.Between("en", "ja"), TranslateSetting.parse("pair:en:ja"))
        assertEquals("pair:en:ja", TranslateSetting.Between("en", "ja").code)
        // a damaged pair is nothing rather than a crash
        assertEquals(TranslateSetting.Off, TranslateSetting.parse("pair:en"))
        assertEquals(TranslateSetting.Off, TranslateSetting.parse("pair::ja"))
    }

    @Test
    fun aPairWritesTheOtherLanguageFromWhatWasHeard() {
        val pair = TranslateSetting.Between("en", "ja")
        // the detector or the setting said which language was spoken
        assertEquals("ja", pair.targetFor("en", "whatever"))
        assertEquals("en", pair.targetFor("ja", "whatever"))
        // nobody said: the script of the text decides
        assertEquals("en", pair.targetFor(null, "駅はどこですか"))
        assertEquals("ja", pair.targetFor(null, "Where is the station?"))
        assertEquals("ja", pair.targetFor("auto", "Two tickets to Otaru, please."))
        // a pair with no Japanese or Chinese side cannot be told apart by script
        assertNull(TranslateSetting.Between("en", "pt").targetFor(null, "Onde fica a estação?"))
        assertEquals("pt", TranslateSetting.Between("en", "pt").targetFor("en", "Where is the station?"))
    }

    @Test
    fun theReplyIsOnlyTheTranslation() {
        assertEquals("駅はどこですか？", Translator.clean("駅はどこですか？"))
        assertEquals("駅はどこですか？", Translator.clean("<think>\nsome reasoning\n</think>\n\n駅はどこですか？"))
        assertEquals("駅はどこですか？", Translator.clean("Translation: 「駅はどこですか？」"))
        assertEquals("Where is the station?", Translator.clean("\"Where is the station?\"\n\nNote: 駅 means station."))
        assertEquals("", Translator.clean("   "))
    }

    @Test
    fun theInstructionNamesTheLanguageInEnglish() {
        assertTrue(Translator.systemPrompt("ja").contains("into Japanese."))
        assertTrue(Translator.systemPrompt("en").contains("into English."))
        assertEquals("Slovenian", Translator.languageName("sl"))
        assertEquals("Finnish", Translator.languageName("fi"))
    }
}
