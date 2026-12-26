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
        // the side spoken, read from the script, for the marks and the translator's prompt when nothing detected it
        assertEquals("ja", pair.spokenSideOf("甲殻類アレルギーがあります"))
        assertEquals("en", pair.spokenSideOf("I have a shellfish allergy"))
        // a pair with no Japanese or Chinese side is told apart by its words instead (LanguageGuess)
        assertEquals("pt", TranslateSetting.Between("en", "pt").spokenSideOf("Onde fica a estação de comboios?"))
        assertEquals("en", TranslateSetting.Between("en", "pt").targetFor(null, "Onde fica a estação de comboios?"))
        assertEquals("pt", TranslateSetting.Between("en", "pt").targetFor("en", "Where is the station?"))
        assertNull(TranslateSetting.Between("en", "pt").spokenSideOf("Lisboa")) // one name settles nothing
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

    @Test
    fun plamoIsAskedInItsOwnTaggedFormat() {
        assertEquals(Translator.Family.PLAMO, Translator.family("plamo3"))
        assertEquals(Translator.Family.CHAT, Translator.family("qwen3"))
        assertEquals(Translator.Family.CHAT, Translator.family(null))
        assertEquals(
            "<|plamo:tag|>dataset<|plamo:msg|>translation" +
                "<|plamo:tag|>input<|plamo:key|>lang<|plamo:val|>English<|plamo:msg|>Where is the nearest station?" +
                "<|plamo:tag|>output<|plamo:key|>lang<|plamo:val|>Japanese<|plamo:key|>form<|plamo:val|>polite<|plamo:msg|>",
            Translator.plamoPrompt("en", "ja", "Where is the nearest station?")
        )
        // into English there is no form to ask for
        assertTrue(Translator.plamoPrompt("ja", "en", "駅はどこですか").endsWith("<|plamo:val|>English<|plamo:msg|>"))
        // a tag the model may echo after its answer is not part of the translation
        assertEquals("一番近い駅はどこですか？", Translator.clean("一番近い駅はどこですか？<|plamo:tag|>input"))
    }

    @Test
    fun hyMt3IsAskedTheWayItsCardSays() {
        assertEquals(Translator.Family.HYMT, Translator.family("hunyuan-dense"))
        assertEquals(Translator.Family.PLAMO, Translator.family("plamo3"))
        assertEquals(Translator.Family.CHAT, Translator.family("qwen3"))
        val p = Translator.hymtPrompt("pt", "Where is the station?")
        assertTrue(p.startsWith("<\uFF5Chy_begin\u2581of\u2581sentence\uFF5C><\uFF5Chy_User\uFF5C>Translate the following text into Portuguese."))
        assertTrue(p.endsWith("Where is the station?<\uFF5Chy_Assistant\uFF5C>"))
        // a stray end token after the answer is dropped
        assertEquals("Onde fica a estação?", Translator.clean("Onde fica a estação?<\uFF5Chy_place\u2581holder\u2581no\u25812\uFF5C>"))
    }
}
