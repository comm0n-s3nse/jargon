package kaizo.co.WhisperVoiceKeyboard

import kaizo.co.WhisperVoiceKeyboard.translate.LanguageGuess
import kaizo.co.WhisperVoiceKeyboard.translate.TranslateSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageGuessTest {
    private fun side(pair: String, text: String) = (TranslateSetting.parse(pair) as TranslateSetting.Between).spokenSideOf(text)

    @Test
    fun theWordsTellAPortugueseSentenceFromAnEnglishOne() {
        // what Cohere Nano heard on the street clips of 2026-12-25
        assertEquals("pt", side("pair:en:pt", "Então, já nos conhecemos há bastantes anos, não é? Agora voltamos a encontrar."))
        assertEquals("pt", side("pair:en:pt", "Eh fiz várias vindimas eh na Quinta do Valado, eh também estive no hotel, temos um hotel muito bonito."))
        assertEquals("en", side("pair:en:pt", "So we've known each other for quite some years, right? Now we're meeting again."))
        assertEquals("en", side("pair:en:pt", "Where is the train station, please?"))
    }

    @Test
    fun theOtherPairsToo() {
        assertEquals("es", side("pair:en:es", "¿Dónde está la estación de tren, por favor?"))
        assertEquals("fr", side("pair:en:fr", "Où est la gare, s'il vous plaît ? Je ne sais pas."))
        assertEquals("de", side("pair:en:de", "Wo ist der Bahnhof, bitte? Ich habe eine Frage."))
        assertEquals("it", side("pair:en:it", "Dov'è la stazione, per favore? Non lo so."))
        assertEquals("sl", side("pair:en:sl", "Kje je železniška postaja, prosim? Ne vem."))
        assertEquals("en", side("pair:en:sl", "I would like a table for two, please."))
    }

    @Test
    fun aWordOrTwoDoesNotDecide() {
        assertNull(side("pair:en:pt", "Ok"))
        assertNull(side("pair:en:pt", "Lisboa"))
        assertNull(LanguageGuess.guess("hello there", listOf("en", "ja"))) // Japanese has no word list; the script rule handles that pair
    }

    @Test
    fun theScriptRuleStillSettlesJapanese() {
        assertEquals("ja", side("pair:en:ja", "駅はどこですか"))
        assertEquals("en", side("pair:en:ja", "Where is the station?"))
    }
}
