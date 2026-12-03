package com.capyreader.app.translate

/** Han characters: the base block, extension A, and the compatibility ideographs. */
internal fun Char.isHan(): Boolean {
    val code = code

    return code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF
}

/** Kana, so an article that mixes kanji into Japanese is still worth translating. */
private fun Char.isKana(): Boolean {
    val code = code

    return code in 0x3040..0x30FF || code in 0x31F0..0x31FF || code in 0xFF66..0xFF9F
}

/**
 * Whether [text] is already Chinese, in which case translating it into Chinese would only
 * echo it back.
 *
 * A single Han character is enough, as the reader asked: an article that is already in
 * Chinese must not be sent to the endpoint at all. Japanese is exempt because its kana
 * make it a different language, even though it borrows Han characters.
 */
fun String.containsChinese(): Boolean {
    var hasHan = false

    for (character in this) {
        if (character.isKana()) {
            return false
        }

        if (character.isHan()) {
            hasHan = true
        }
    }

    return hasHan
}
