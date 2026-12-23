package kaizo.co.WhisperVoiceKeyboard

import android.text.InputType

/** The characters that end a sentence, in the Latin scripts and in Japanese and Chinese. */
const val SENTENCE_ENDS = ".!?。！？"

/** A character of Japanese or Chinese writing (kana, ideographs, their punctuation and fullwidth forms). */
fun isCjk(c: Char): Boolean = c.code in 0x3000..0x30FF || c.code in 0x3400..0x4DBF ||
    c.code in 0x4E00..0x9FFF || c.code in 0xF900..0xFAFF || c.code in 0xFF00..0xFFEF

/** Mostly Japanese or Chinese: written without spaces between words, so a dictation in it gets none around it. */
fun isCjkText(text: String): Boolean {
    val letters = text.count { it.isLetterOrDigit() || isCjk(it) }
    return letters > 0 && text.count { isCjk(it) } * 2 >= letters
}

/** A one-line text box: a search bar, an address or menu entry. Not a message or a note. */
fun isSingleLineField(inputType: Int): Boolean =
    inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0

/**
 * A single word is rarely a sentence: a name in a form, a reply, a search. The model ends it with
 * a period anyway; that comes off. "?" and "!" stay, they were meant.
 */
fun withoutLoneWordPeriod(text: String): String {
    val t = text.trim()
    val word = t.dropLast(1)
    // a Japanese sentence has no spaces in it, so it is not one word
    val lone = t.endsWith('.') && !t.endsWith("..") && word.isNotEmpty() && word.none { it.isWhitespace() } &&
        word.any { it.isLetterOrDigit() } && word.none { isCjk(it) }
    return if (lone) word else text
}

/**
 * What goes in a one-line box is a word or a phrase, not a sentence, so the model's closing
 * period or comma is dropped when the text is a single sentence. ! and ? are kept, and so is
 * anything with sentence ends inside it ("Go. Now.").
 */
fun withoutClosingPunctuation(text: String): String {
    val t = text.trimEnd()
    val body = t.trimEnd('.', ',', ';', ':', '。', '、')
    if (body.length == t.length || body.isEmpty()) return t
    if (body.any { it in SENTENCE_ENDS }) return t
    return body
}

/** Only the first letter changes; "I", "I'm" and acronyms like "NASA" keep their capital. */
fun matchFirstLetterCase(text: String, upper: Boolean): String {
    val i = text.indexOfFirst { !it.isWhitespace() }
    if (i < 0 || !text[i].isLetter()) return text
    val c = text[i]
    val changed = if (upper) {
        c.uppercaseChar()
    } else {
        val next = text.getOrNull(i + 1)
        val keep = next?.isUpperCase() == true || (c == 'I' && next?.isLetter() != true)
        if (keep) c else c.lowercaseChar()
    }
    return text.substring(0, i) + changed + text.substring(i + 1)
}

/**
 * The pieces of one recording as one text: a space between pieces (none around Japanese or Chinese),
 * and a piece that continues a sentence loses the capital the model gave it.
 */
fun joinPieces(parts: List<String>): String {
    val out = StringBuilder()
    for (p in parts) {
        if (p.isEmpty()) continue
        if (out.isEmpty()) { out.append(p); continue }
        val last = out.last()
        val piece = if (last !in SENTENCE_ENDS && last != '\n') matchFirstLetterCase(p, upper = false) else p
        // Japanese and Chinese pieces join with nothing between them
        if (!isCjk(last) && !isCjk(p.first())) out.append(' ')
        out.append(piece)
    }
    return out.toString()
}
