package com.capyreader.app.ui.articles.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult

/**
 * Handles a long press on a paragraph: the reader decides what was selected and opens
 * its own menu, because the Android selection toolbar is an ActionMode the system fills
 * with its own entries.
 */
internal val LocalParagraphSelection =
    staticCompositionLocalOf<((Int, TextLayoutResult, Offset) -> Unit)?> { null }

internal fun Modifier.longPressSelection(
    text: String,
    enabled: Boolean,
    onLongPress: (Offset) -> Unit,
): Modifier {
    if (!enabled) return this

    return pointerInput(text) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

            onLongPress(press.position)
        }
    }
}

private val WORD_SEPARATORS = setOf(
    ' ', '\t', '\n', '\u00a0',
    '.', ',', ';', ':', '!', '?', '"', '\'', '’', '‘', '“', '”', '«', '»',
    '(', ')', '[', ']', '{', '}', '<', '>', '—', '–', '-', '_', '/', '\\', '|',
    '@', '#', '$', '%', '^', '&', '*', '+', '=', '~', '`',
)

/**
 * The word around [offset], or the whole paragraph when the character there is CJK:
 * a Chinese "word" is not delimited by spaces, so the paragraph is the smallest unit
 * worth offering.
 */
internal fun wordRangeAt(text: String, offset: Int): IntRange? {
    if (text.isEmpty()) return null

    val start = offset.coerceIn(0, text.length - 1)
    val char = text[start]

    if (char.isCjk()) {
        val first = text.indexOfFirst { !it.isWhitespace() }
        val last = text.indexOfLast { !it.isWhitespace() }

        return if (first in 0..last) first..last else null
    }

    if (char in WORD_SEPARATORS || char.isWhitespace()) {
        // A press on a separator takes the word just before it.
        val before = (start - 1 downTo 0).firstOrNull { text[it] !in WORD_SEPARATORS && !text[it].isWhitespace() }
            ?: return null

        return wordRangeAt(text, before)
    }

    val first = (start downTo 0).firstOrNull { text[it] in WORD_SEPARATORS || text[it].isWhitespace() }
        ?.plus(1) ?: 0
    val last = (start until text.length)
        .firstOrNull { text[it] in WORD_SEPARATORS || text[it].isWhitespace() }
        ?.minus(1) ?: (text.length - 1)

    return if (first <= last) first..last else null
}

private fun Char.isCjk(): Boolean = this in '\u3400'..'\u4dbf' ||
    this in '\u4e00'..'\u9fff' ||
    this in '\uf900'..'\ufaff'
