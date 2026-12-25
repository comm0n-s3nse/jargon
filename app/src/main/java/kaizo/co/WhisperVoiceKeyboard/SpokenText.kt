package kaizo.co.WhisperVoiceKeyboard

/**
 * Words people say for things they cannot type by voice: punctuation at the start or end of
 * what was said ("question mark", "period"), and a few emoji ("smiley face", "facepalm").
 * The model writes them out as words; these turn them into the characters.
 *
 * The English phrases work in every language, since "lol" and "smiley face" travel; a language
 * can add its own phrases, which are active only while that language is the one spoken, so the
 * sounds of one language never trigger another's emoji.
 */
object SpokenText {
    /**
     * [text] with the spoken marks replaced; [attachLeft] when it starts with punctuation, which
     * belongs to the word before the cursor; [bare] when it is whitespace to commit exactly as is.
     */
    data class Result(val text: String, val attachLeft: Boolean, val bare: Boolean = false)

    /** One mark, the way it is shown in the list, and the ways people say it (a regex). [edges]: also at the start or end of a dictation, not only on its own. */
    data class SpokenMark(val label: String, val said: String, val mark: String, val edges: Boolean = true, val after: String? = null)

    /** One emoji, the way it is shown in the list, and the ways people say it (a regex). */
    data class SpokenEmoji(val label: String, val said: String, val emoji: String)

    val PUNCTUATION = listOf(
        SpokenMark("question mark", "question mark", "?"),
        SpokenMark("exclamation point", "exclamation (?:point|mark)", "!"),
        SpokenMark("period", "period|full stop", "."),
        SpokenMark("comma", "comma", ","),
        SpokenMark("semicolon", "semi ?colon", ";"),
        SpokenMark("colon", "colon", ":"),
        SpokenMark("hyphen", "hyphen|dash", "-"),
        SpokenMark("dot dot dot", "dot dot dot|ellipsis", "..."),
        SpokenMark("new line", "new ?line", "\n"),
    )

    val EMOJI = listOf(
        SpokenEmoji("smiley face", "smil(?:e?y|ie) face", "🙂"), // also "smily", "smilie", as heard
        SpokenEmoji("smiling face", "smiling face", "😊"),
        SpokenEmoji("wink(y) face", "win[kg]y? face", "😉"), // Canary hears "wing face"
        SpokenEmoji("hug face", "hug(?:ging)? face", "🤗"),
        SpokenEmoji("laughing face", "laughing face", "😆"),
        SpokenEmoji("cry laugh", "cry(?:ing)? laugh(?:ing)?", "😂"),
        SpokenEmoji("sweat smile", "sweat (?:smile|laugh)", "😅"),
        SpokenEmoji("grimace", "grimac(?:e|ing)(?: face)?", "😬"),
        SpokenEmoji("sad face", "sad face", "🙁"),
        SpokenEmoji("crying face", "crying face", "😢"),
        SpokenEmoji("eye roll", "eye ?roll", "🙄"),
        SpokenEmoji("facepalm", "face ?palm", "🤦"),
        SpokenEmoji("shrug emoji", "shrug emoji", "🤷"),
        SpokenEmoji("thumbs up", "thumbs up", "👍"),
        SpokenEmoji("thumbs down", "thumbs down", "👎"),
        SpokenEmoji("clapping hands", "clapping hands", "👏"),
        SpokenEmoji("folded hands", "folded hands", "🙏"),
        SpokenEmoji("heart emoji", "heart emoji", "❤️"),
        SpokenEmoji("fire emoji", "fire emoji", "🔥"),
        SpokenEmoji("party popper", "party popper", "🎉"),
        SpokenEmoji("skull emoji", "skull emoji", "💀"),
        SpokenEmoji("rocket emoji", "rocket emoji", "🚀"),
        SpokenEmoji("hundred emoji", "hundred emoji", "💯"),
        SpokenEmoji("sparkle emoji", "sparkles? emoji", "✨"),
        SpokenEmoji("sun emoji", "sun emoji", "☀️"),
        SpokenEmoji("see no evil", "see no evil|monkey (?:covering (?:its |his )?)?eyes|shy monkey", "🙈"),
    )

    // Japanese: what must come right before a hiragana mark word, and the word for emoji
    private const val JA_FINAL = """^|です|ます|だ|た|て|ね|よ|か|な|ん|い|う|る|の|[。、,.!?！？\s]"""
    private const val JA_EMOJI = "の?(?:絵文字|えもじ|エモジ)"

    // Phrases of other languages, written the way their speakers name the marks and the pictures.
    // Drafted from dictionaries, not by native speakers yet: corrections welcome. Diacritics are
    // optional in the match, since the models often drop them.
    val LOCAL_MARKS: Map<String, List<SpokenMark>> = mapOf(
        "pt" to listOf(
            SpokenMark("ponto de interrogação", "ponto de interrogação", "?"),
            SpokenMark("ponto de exclamação", "ponto de exclamação", "!"),
            SpokenMark("ponto final", "ponto final", "."),
            SpokenMark("ponto", "ponto", ".", edges = false), // "ao ponto" is a phrase; alone it is the mark
            SpokenMark("vírgula", "vírgula", ","),
            SpokenMark("ponto e vírgula", "ponto e vírgula", ";"),
            SpokenMark("dois pontos", "dois pontos", ":"),
            SpokenMark("hífen", "hífen|travessão", "-"),
            SpokenMark("reticências", "reticências", "..."),
            SpokenMark("nova linha", "nova linha|quebra de linha", "\n"),
        ),
        "ja" to listOf(
            // the hiragana forms also end common verbs (始まる, 止まる), so they count only after a
            // sentence-final syllable or a pause; the katakana and kanji forms stand on their own
            SpokenMark("まる（句点）", "まる", "。", after = JA_FINAL),
            SpokenMark("まる（句点）", "マル|丸|句点", "。"),
            SpokenMark("てん（読点）", "てん", "、", after = JA_FINAL),
            SpokenMark("てん（読点）", "テン|読点", "、"),
            SpokenMark("はてな", "はてな|ハテナ|疑問符|クエスチョンマーク", "？"),
            SpokenMark("びっくりマーク", "びっくりマーク|ビックリマーク|びっくりまーく|感嘆符", "！"),
            SpokenMark("なかぐろ", "なかぐろ|中黒|中点", "・"),
            SpokenMark("かいぎょう（改行）", "かいぎょう|改行", "\n"),
        ),
        "sl" to listOf(
            SpokenMark("vprašaj", "vprašaj", "?"),
            SpokenMark("klicaj", "klicaj", "!"),
            SpokenMark("pika", "pika", "."),
            SpokenMark("vejica", "vejica", ","),
            SpokenMark("podpičje", "podpičje", ";"),
            SpokenMark("dvopičje", "dvopičje", ":"),
            SpokenMark("vezaj", "vezaj|pomišljaj", "-"),
            SpokenMark("tri pike", "tri pike", "..."),
            SpokenMark("nova vrstica", "nova vrstica", "\n"),
        ),
    )

    val LOCAL_EMOJI: Map<String, List<SpokenEmoji>> = mapOf(
        "pt" to listOf(
            SpokenEmoji("carinha feliz", "carinha (?:feliz|sorridente)", "🙂"),
            SpokenEmoji("piscadela", "piscadela|carinha piscando", "😉"),
            SpokenEmoji("abraço emoji", "abraço emoji", "🤗"),
            SpokenEmoji("carinha rindo", "carinha rindo", "😆"),
            SpokenEmoji("chorando de rir", "chorando de rir", "😂"),
            SpokenEmoji("riso nervoso", "riso nervoso", "😅"),
            SpokenEmoji("careta", "careta", "😬"),
            SpokenEmoji("carinha triste", "carinha triste", "🙁"),
            SpokenEmoji("carinha chorando", "carinha chorando", "😢"),
            SpokenEmoji("olhos revirados", "olhos revirados", "🙄"),
            SpokenEmoji("mão na cara", "mão na cara", "🤦"),
            SpokenEmoji("dar de ombros", "dar de ombros", "🤷"),
            SpokenEmoji("joinha", "joinha|polegar para cima", "👍"),
            SpokenEmoji("polegar para baixo", "polegar para baixo", "👎"),
            SpokenEmoji("palmas", "palmas emoji|aplausos", "👏"),
            SpokenEmoji("mãos juntas", "mãos juntas", "🙏"),
            SpokenEmoji("coração emoji", "coração emoji", "❤️"),
            SpokenEmoji("fogo emoji", "fogo emoji", "🔥"),
            SpokenEmoji("festa emoji", "festa emoji", "🎉"),
            SpokenEmoji("caveira emoji", "caveira emoji", "💀"),
            SpokenEmoji("foguete emoji", "foguete emoji", "🚀"),
            SpokenEmoji("cem emoji", "cem emoji", "💯"),
            SpokenEmoji("brilhos emoji", "brilhos? emoji", "✨"),
            SpokenEmoji("sol emoji", "sol emoji", "☀️"),
            SpokenEmoji("macaco tapando os olhos", "macaco tapando os olhos", "🙈"),
        ),
        "ja" to listOf(
            // "〜の絵文字": the word "emoji" keeps 笑顔 or ハート in ordinary speech as they are
            SpokenEmoji("笑顔の絵文字", "(?:笑顔|スマイル|にこにこ)$JA_EMOJI", "🙂"),
            SpokenEmoji("ウインクの絵文字", "ウ[イィ]ンク$JA_EMOJI", "😉"),
            SpokenEmoji("泣き笑いの絵文字", "泣き笑い$JA_EMOJI", "😂"),
            SpokenEmoji("照れ笑いの絵文字", "照れ笑い$JA_EMOJI", "😅"),
            SpokenEmoji("しかめっ面の絵文字", "しかめっ?面$JA_EMOJI", "😬"),
            SpokenEmoji("泣き顔の絵文字", "泣き顔$JA_EMOJI", "😢"),
            SpokenEmoji("呆れ顔の絵文字", "(?:呆れ顔|白目)$JA_EMOJI", "🙄"),
            SpokenEmoji("やれやれの絵文字", "やれやれ$JA_EMOJI", "🤦"),
            SpokenEmoji("お手上げの絵文字", "お手上げ$JA_EMOJI", "🤷"),
            SpokenEmoji("いいねの絵文字", "(?:いいね|サムズアップ|グッド)$JA_EMOJI", "👍"),
            SpokenEmoji("よくないねの絵文字", "(?:よくないね|サムズダウン|バッド)$JA_EMOJI", "👎"),
            SpokenEmoji("拍手の絵文字", "拍手$JA_EMOJI", "👏"),
            SpokenEmoji("お願いの絵文字", "(?:お願い|合掌)$JA_EMOJI", "🙏"),
            SpokenEmoji("ハートの絵文字", "ハート$JA_EMOJI", "❤️"),
            SpokenEmoji("炎の絵文字", "(?:炎|ファイ[アヤ]ー|火)$JA_EMOJI", "🔥"),
            SpokenEmoji("クラッカーの絵文字", "(?:クラッカー|パーティー|お祝い)$JA_EMOJI", "🎉"),
            SpokenEmoji("ドクロの絵文字", "(?:ドクロ|どくろ|骸骨)$JA_EMOJI", "💀"),
            SpokenEmoji("ロケットの絵文字", "ロケット$JA_EMOJI", "🚀"),
            SpokenEmoji("百点の絵文字", "(?:百点|100点|ひゃくてん)$JA_EMOJI", "💯"),
            SpokenEmoji("キラキラの絵文字", "(?:キラキラ|きらきら)$JA_EMOJI", "✨"),
            SpokenEmoji("太陽の絵文字", "(?:太陽|お日様)$JA_EMOJI", "☀️"),
            SpokenEmoji("見ざるの絵文字", "(?:見ざる|目隠し猿)$JA_EMOJI", "🙈"),
        ),
        "sl" to listOf(
            SpokenEmoji("nasmejan obraz", "nasmejan obraz", "🙂"),
            SpokenEmoji("pomežik", "pomežik|mežikajoč obraz", "😉"),
            SpokenEmoji("objem emoji", "objem emoji", "🤗"),
            SpokenEmoji("smejoči obraz", "smejoči obraz", "😆"),
            SpokenEmoji("jok od smeha", "jok od smeha", "😂"),
            SpokenEmoji("živčen smeh", "živčen smeh", "😅"),
            SpokenEmoji("grimasa", "grimasa", "😬"),
            SpokenEmoji("žalosten obraz", "žalosten obraz", "🙁"),
            SpokenEmoji("jokajoči obraz", "jokajoči obraz", "😢"),
            SpokenEmoji("zavijanje z očmi", "zavijanje z očmi", "🙄"),
            SpokenEmoji("roka na obrazu", "roka na obrazu", "🤦"),
            SpokenEmoji("skomig", "skomig(?: z rameni)?", "🤷"),
            SpokenEmoji("palec gor", "palec gor", "👍"),
            SpokenEmoji("palec dol", "palec dol", "👎"),
            SpokenEmoji("ploskanje", "ploskanje", "👏"),
            SpokenEmoji("sklenjene roke", "sklenjene roke", "🙏"),
            SpokenEmoji("srce emoji", "srce emoji", "❤️"),
            SpokenEmoji("ogenj emoji", "ogenj emoji", "🔥"),
            SpokenEmoji("zabava emoji", "zabava emoji", "🎉"),
            SpokenEmoji("lobanja emoji", "lobanja emoji", "💀"),
            SpokenEmoji("raketa emoji", "raketa emoji", "🚀"),
            SpokenEmoji("sto emoji", "sto emoji", "💯"),
            SpokenEmoji("iskrice emoji", "iskrice emoji", "✨"),
            SpokenEmoji("sonce emoji", "sonce emoji", "☀️"),
            SpokenEmoji("opica z zakritimi očmi", "opica z zakritimi očmi", "🙈"),
        ),
    )

    private val LOCAL_SPACE = mapOf("pt" to "espaço", "sl" to "presledek", "ja" to "スペース|すぺーす")
    // written without spaces between words: phrases are found inside the text, not between gaps
    private val NO_SPACE_LANGS = setOf("ja", "zh", "yue")

    /** The marks in force for [lang]: its own first, then the English ones, which always work. */
    fun marksFor(lang: String): List<SpokenMark> = LOCAL_MARKS[code(lang)].orEmpty() + PUNCTUATION
    /** The same, one row per label, for the list in settings. */
    fun shownMarksFor(lang: String): List<SpokenMark> = marksFor(lang).distinctBy { it.label }
    fun emojiFor(lang: String): List<SpokenEmoji> = LOCAL_EMOJI[code(lang)].orEmpty() + EMOJI
    fun hasLocal(lang: String) = code(lang) in LOCAL_MARKS || code(lang) in LOCAL_EMOJI

    private fun code(lang: String) = lang.lowercase().take(2)

    // diacritics are optional when matching: "vprasaj" is "vprašaj" to the person who said it
    private val FOLD = mapOf(
        'á' to "[áa]", 'à' to "[àa]", 'ã' to "[ãa]", 'â' to "[âa]", 'é' to "[ée]", 'ê' to "[êe]", 'í' to "[íi]",
        'ó' to "[óo]", 'ô' to "[ôo]", 'õ' to "[õo]", 'ú' to "[úu]", 'ç' to "[çc]", 'č' to "[čc]", 'š' to "[šs]", 'ž' to "[žz]",
    )
    private fun fold(p: String) = buildString { for (c in p) append(FOLD[c] ?: c.toString()) }

    // the model sometimes writes "cry, laugh" or "hug-face" for a two-word phrase: any gap counts
    // ("winkface", "hug-face", "cry, laugh" are all the same phrase to the person who said it)
    private fun loose(said: String) = fold(said.replace(" ?", " ").replace(" ", """[\s,\-]*"""))

    private val IC = RegexOption.IGNORE_CASE

    /** The compiled rules for one language. */
    private class Rules(lang: String) {
        val marks = marksFor(lang)
        val emojis = emojiFor(lang)
        /** Words are separated by spaces (not in Japanese or Chinese): phrases must sit between gaps. */
        val spaced = lang !in NO_SPACE_LANGS
        private val edgeMarks = marks.filter { it.edges }
        // a mark's pattern, with the guard on what comes before it when it has one; the guard is a
        // lookbehind, so the text a group captures is the phrase alone
        private fun pat(m: SpokenMark) = if (m.after != null) "(?:(?<=${m.after})(?:${loose(m.said)}))" else "(?:${loose(m.said)})"
        private val phrasesAll = marks.joinToString("|") { pat(it) }
        private val phrasesEdge = edgeMarks.joinToString("|") { pat(it) }
        private fun alt(mark: String) = marks.filter { it.mark == mark }.joinToString("|") { pat(it) }
        private fun alt(some: List<SpokenMark>) = some.joinToString("|") { pat(it) }
        // the pieces that differ between spaced and unspaced writing
        private val gap = if (spaced) """\s+""" else """[\s、,]*"""
        private val notWord = if (spaced) """(?![\p{L}\p{N}])""" else ""
        private val notWordBefore = if (spaced) """(?<![\p{L}\p{N}])""" else ""
        private val closers = if (spaced) "[.,!?]" else "[.,!?。、！？]"
        private val pauses = if (spaced) "[,;:]" else "[,;:、]"
        val spaceOnly = Regex("""^\s*(?:space${LOCAL_SPACE[lang]?.let { "|" + fold(it) } ?: ""})$closers*\s*$""", IC)
        // "Question mark." / "Period, do you need anything" at the very start
        val leading = Regex("""^\s*($phrasesEdge)$notWord$closers*\s*""", IC)
        // "...anything else question mark." / "...else, comma" at the very end
        val trailing = Regex("""[.,;:。、]?$gap($phrasesEdge)$notWord$closers*\s*$""", IC)
        // the whole thing is one spoken mark
        val only = Regex("""^\s*($phrasesAll)$notWord$closers*\s*$""", IC)
        // "well hyphen known" between two words joins them: the one mark that belongs in the middle
        val joiner = Regex("""(?<=[\p{L}\p{N}])[\s,]+(?:${alt("-")})[\s,]+(?=[\p{L}\p{N}])""", IC)
        // "wait dot dot dot what" trails off in the middle: "wait... what"
        val trailOff = Regex("""(?<=[\p{L}\p{N}])[\s,]+(?:${alt("...")})[\s,.]+(?=[\p{L}\p{N}])""", IC)
        // "great news today, exclamation point. We leave at six": a sentence-ender the model closed
        // with its own punctuation ends the sentence in the middle of a dictation. "period" also
        // needs the model's comma before it, since "the end of the period. Next" is prose.
        private val enders = edgeMarks.filter { it.mark in setOf("?", "!", "？", "！") }
        private val stops = edgeMarks.filter { it.mark == "." || it.mark == "。" }
        val midSentence = Regex(
            if (spaced) """(?<=[\p{L}\p{N}])(?:[,;:]\s+(${alt(enders + stops)})|\s+(${alt(enders)}))$notWord$closers+\s+(?=\S)"""
            else """(?<=[\p{L}\p{N}])(?:$pauses?$gap(${alt(enders + stops)})|$gap(${alt(enders)}))$closers+\s*(?=\S)""", IC
        )
        // "first line new line second line" breaks the line in the middle
        val lineBreak = Regex(
            if (spaced) """[\s,]*[.,]?\s+(?:${alt("\n")})[\s,.]+(?=\S)"""
            else """[\s、,]*[.,。、]?$gap(?:${alt("\n")})[\s、,.。]*(?=\S)""", IC
        )
        val matchers = marks.map { Regex(loose(it.said), IC) to it.mark }
        fun mark(word: String) = matchers.first { it.first.matches(word) }.second

        private val emojiPhrases = emojis.joinToString("|") { "(?:${loose(it.said)})" }
        // the phrase as whole words, swallowing a period the model may put after it
        val emoji = Regex("""$notWordBefore($emojiPhrases)$notWord${if (spaced) "\\.?" else "[.。]?"}""", IC)
        val emojiMatchers = emojis.map { Regex(loose(it.said), IC) to it.emoji }
        private val emojiChars = emojis.joinToString("|") { Regex.escape(it.emoji) }
        // the pause before "laughing face" comes out as a comma: "a goof, 😂" reads wrong, so the comma goes
        val commaBefore = Regex("""\s*$pauses\s*(?=(?:$emojiChars))""")
        val commaAfter = Regex("""(?<=(?:$emojiChars))\s*$pauses(?=\s|$)""")
    }

    private val cache = HashMap<String, Rules>()
    private fun rules(lang: String): Rules = synchronized(cache) { cache.getOrPut(code(lang)) { Rules(code(lang)) } }

    /**
     * Spoken punctuation at the start or end becomes the character. Only there: "the period of
     * time" in the middle stays words. [capitalize] starts a new sentence after . ! ? (off in
     * casual mode). [lang] is the language spoken, whose own phrases join the English ones.
     * [capitalizeFirst] is whether the first letter of the whole text starts a sentence; false when
     * the dictation continues a sentence (the keyboard decides from the text before the cursor).
     */
    fun punctuation(text: String, capitalize: Boolean = true, lang: String = "en", capitalizeFirst: Boolean = capitalize): Result {
        val r = rules(lang)
        if (r.spaceOnly.matches(text)) return Result(" ", attachLeft = false, bare = true)
        r.only.find(text)?.let { m ->
            val p = r.mark(m.groupValues[1])
            return Result(p, attachLeft = p != "\n", bare = p == "\n")
        }
        var out = r.trailOff.replace(r.joiner.replace(text, "-"), "... ")
        out = endSentences(out, r, capitalize)
        out = r.lineBreak.replace(out) { "\n" }
        // every line after a spoken "new line" starts a sentence; the first line only when the
        // caller says so (it may continue a sentence the cursor sits in the middle of)
        if (capitalize) out = out.split("\n").mapIndexed { i, line -> if (i == 0 && !capitalizeFirst) line else upperFirst(line) }.joinToString("\n")
        var attachLeft = false
        r.leading.find(out)?.let { m ->
            val p = r.mark(m.groupValues[1])
            var rest = out.substring(m.range.last + 1)
            rest = if (p in SENTENCE_ENDS) {
                if (capitalize) upperFirst(rest) else rest
            } else {
                lowerFirst(rest)
            }
            out = when {
                p == "-" || !r.spaced -> "$p$rest"
                p == "\n" -> "$p${if (capitalize) upperFirst(rest) else rest}"
                else -> "$p $rest"
            }
            attachLeft = p != "\n"
        }
        r.trailing.find(out)?.let { m ->
            out = out.substring(0, m.range.first) + r.mark(m.groupValues[1])
        }
        return Result(out, attachLeft)
    }

    // a sentence-ender spoken in the middle: the mark, a space, and the next word capitalized
    private fun endSentences(text: String, r: Rules, capitalize: Boolean): String {
        val out = StringBuilder()
        var at = 0
        for (m in r.midSentence.findAll(text)) {
            val said = m.groupValues[1].ifEmpty { m.groupValues[2] }
            out.append(text, at, m.range.first).append(r.mark(said)).append(' ')
            at = m.range.last + 1
            if (capitalize && at < text.length) {
                out.append(text[at].uppercaseChar())
                at++
            }
        }
        return out.append(text, at, text.length).toString()
    }

    /** Spoken emoji anywhere in [text] become the emoji, with no comma stuck to them. */
    fun emoji(text: String, lang: String = "en"): String {
        val r = rules(lang)
        val out = r.emoji.replace(text) { m ->
            val said = m.groupValues[1]
            r.emojiMatchers.first { it.first.matches(said) }.second
        }
        if (out == text) return text
        return r.commaAfter.replace(r.commaBefore.replace(out, if (r.spaced) " " else ""), "").trim()
    }

    // chat shorthand reads as lowercase; the model writes it in capitals
    private val slang = Regex("""\b(lol|lmao|rofl|imo|imho|tbh|idk|btw|smh|brb|afaik|ikr|aka)\b""", IC)

    /** "LOL" and friends in lowercase, wherever they are. */
    fun chatCase(text: String): String = slang.replace(text) { it.value.lowercase() }

    private fun upperFirst(s: String): String {
        val i = s.indexOfFirst { !it.isWhitespace() }
        return if (i < 0) s else s.substring(0, i) + s[i].uppercaseChar() + s.substring(i + 1)
    }

    // keeps "I" and acronyms, as the first-letter rule elsewhere does
    private fun lowerFirst(s: String): String {
        val i = s.indexOfFirst { !it.isWhitespace() }
        if (i < 0 || !s[i].isUpperCase()) return s
        val next = s.getOrNull(i + 1)
        if (next?.isUpperCase() == true || (s[i] == 'I' && next?.isLetter() != true)) return s
        return s.substring(0, i) + s[i].lowercaseChar() + s.substring(i + 1)
    }
}
