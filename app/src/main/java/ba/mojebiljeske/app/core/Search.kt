package ba.mojebiljeske.app.core

import java.text.Normalizer

/**
 * Text prepared for searching: lower case and without accents, so "cevapi" finds "Ćevapi".
 * The length never changes, so a position in the result is also a position in the original.
 */
fun fold(text: String): String {
    val out = CharArray(text.length)
    for (i in text.indices) {
        val c = text[i].lowercaseChar()
        out[i] = when {
            c < '\u0080' || c.isSurrogate() -> c
            c == 'đ' -> 'd'
            else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
        }
    }
    return String(out)
}
