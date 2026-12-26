package kaizo.co.WhisperVoiceKeyboard.translate

/**
 * Which of a few languages a piece of text is in, from its words. For an Interpreter pair there are
 * only two candidates, and a sentence of Portuguese against a sentence of English is settled by its
 * small words and its accented letters; no model is needed. Only languages with a word list here can
 * be told; Japanese, Chinese and Korean are told by script before this is asked (see
 * [TranslateSetting.Between.spokenSideOf]). Null when the text does not say (a lone "ok", a name), so
 * a caller can fall back to a detector or to the side it expected.
 */
object LanguageGuess {
    // the commonest short words of each language, the ones every sentence leans on; a word in two
    // lists counts for both and settles nothing on its own
    private val WORDS: Map<String, Set<String>> = mapOf(
        "en" to setOf("the", "and", "is", "are", "was", "were", "to", "of", "in", "it", "that", "this", "with", "for", "you", "we", "they", "have", "has", "not", "but", "what", "there", "do", "does", "can", "my", "your", "on", "at", "be", "very", "so", "how", "much", "where", "when", "like", "would", "please", "thank", "thanks", "yes", "no", "i'm", "it's", "don't"),
        "pt" to setOf("o", "a", "os", "as", "um", "uma", "de", "do", "da", "dos", "das", "e", "é", "que", "não", "em", "no", "na", "para", "com", "por", "se", "mas", "muito", "mais", "já", "como", "isso", "aqui", "está", "estou", "tem", "temos", "foi", "ser", "você", "eu", "nós", "obrigado", "obrigada", "sim", "também", "então", "ou", "quando", "onde", "bem", "ao", "à", "pelo", "pela", "são", "há"),
        "es" to setOf("el", "la", "los", "las", "un", "una", "de", "del", "y", "que", "no", "en", "para", "con", "por", "se", "pero", "muy", "más", "ya", "como", "esto", "eso", "aquí", "está", "estoy", "tiene", "tenemos", "fue", "ser", "usted", "yo", "nosotros", "gracias", "sí", "también", "entonces", "o", "cuando", "dónde", "donde", "bien", "al", "son", "hay", "es"),
        "fr" to setOf("le", "la", "les", "un", "une", "des", "de", "du", "et", "est", "que", "qui", "ne", "pas", "en", "dans", "pour", "avec", "par", "mais", "très", "plus", "déjà", "comme", "ça", "ici", "c'est", "je", "nous", "vous", "il", "elle", "ils", "merci", "oui", "non", "aussi", "alors", "ou", "quand", "où", "bien", "au", "aux", "sont", "il y a", "suis", "avez", "avons"),
        "de" to setOf("der", "die", "das", "ein", "eine", "und", "ist", "sind", "war", "nicht", "zu", "in", "im", "mit", "für", "auf", "aber", "sehr", "mehr", "schon", "wie", "wo", "wann", "ich", "wir", "sie", "es", "danke", "ja", "nein", "auch", "dann", "oder", "haben", "habe", "hat", "bitte", "gut", "noch", "von", "dem", "den", "an", "bei", "nach", "kann", "können", "möchte"),
        "it" to setOf("il", "lo", "la", "i", "gli", "le", "un", "una", "uno", "di", "del", "della", "e", "è", "che", "non", "in", "nel", "nella", "per", "con", "da", "ma", "molto", "più", "già", "come", "questo", "questa", "qui", "sono", "sei", "ho", "hai", "abbiamo", "grazie", "sì", "anche", "allora", "o", "quando", "dove", "bene", "al", "ci", "c'è", "io", "noi", "lei", "prego"),
        "sl" to setOf("in", "je", "so", "sem", "si", "smo", "ste", "ni", "ne", "da", "se", "na", "v", "za", "z", "s", "pa", "ali", "ki", "ko", "kaj", "kje", "kdaj", "kako", "zelo", "več", "že", "tudi", "lahko", "hvala", "prosim", "ja", "tukaj", "tam", "to", "ta", "jaz", "mi", "vi", "bo", "bil", "bila", "imam", "imamo", "dober", "dobro", "lepo", "še"),
        "nl" to setOf("de", "het", "een", "en", "is", "zijn", "was", "niet", "te", "in", "met", "voor", "op", "maar", "heel", "erg", "meer", "al", "hoe", "waar", "wanneer", "ik", "wij", "we", "je", "u", "dank", "dankjewel", "ja", "nee", "ook", "dan", "of", "hebben", "heb", "heeft", "alstublieft", "goed", "nog", "van", "aan", "bij", "naar", "kan", "kunnen", "wil", "graag"),
        "pl" to setOf("i", "jest", "są", "nie", "to", "w", "z", "na", "do", "się", "że", "ale", "bardzo", "już", "jak", "gdzie", "kiedy", "ja", "my", "pan", "pani", "dziękuję", "tak", "też", "więc", "albo", "czy", "mam", "mamy", "proszę", "dobrze", "jeszcze", "od", "o", "przy", "po", "może", "można", "chcę", "być", "był", "była", "co", "tu", "tam"),
    )

    // letters that belong to one language of a typical pair and not the other
    private val LETTERS: Map<String, String> = mapOf(
        "pt" to "ãõçâêô", "es" to "ñ¿¡", "fr" to "œèêàùç", "de" to "ßäöü", "it" to "ìòù", "sl" to "čšž", "pl" to "ąęłńśźż", "nl" to "ij",
    )

    private val SPLIT = Regex("""[^\p{L}']+""")

    /** The candidate [text] reads as, or null when the words do not settle it. */
    fun guess(text: String, candidates: List<String>): String? {
        val known = candidates.filter { it in WORDS }
        if (known.size < 2) return null
        val words = text.lowercase().split(SPLIT).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val score = known.associateWith { lang ->
            val list = WORDS.getValue(lang)
            val letters = LETTERS[lang].orEmpty()
            words.count { it in list } * 2 + text.count { it.lowercaseChar() in letters && letters.isNotEmpty() }
        }
        val best = score.maxByOrNull { it.value } ?: return null
        val second = score.filterKeys { it != best.key }.values.maxOrNull() ?: 0
        // a clear margin, not a coin toss: two unshared words, or one plus a telling letter
        return if (best.value >= 3 && best.value - second >= 3) best.key else null
    }
}
