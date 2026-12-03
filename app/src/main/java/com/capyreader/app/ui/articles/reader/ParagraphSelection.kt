package com.capyreader.app.ui.articles.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.TextLayoutResult

/**
 * Handles a long press on a paragraph: the reader decides what was selected and opens
 * its own menu, because the Android selection toolbar is an ActionMode the system fills
 * with its own entries.
 */
internal val LocalParagraphSelection =
    staticCompositionLocalOf<((Int, TextLayoutResult, Offset) -> Unit)?> { null }

/** The finger has not been lifted after the long press: grow the selection to this point. */
internal val LocalParagraphSelectionDrag =
    staticCompositionLocalOf<((Int, TextLayoutResult, Offset) -> Unit)?> { null }

internal fun Modifier.longPressSelection(
    text: String,
    enabled: Boolean,
    onLongPress: (Offset) -> Unit,
    onDrag: (Offset) -> Unit = {},
): Modifier {
    if (!enabled) return this

    return pointerInput(text) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

            onLongPress(press.position)

            // Every other Android text view lets the finger keep travelling after the word
            // is picked; without it the selection can only be changed by the handles.
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                if (change.positionChanged()) {
                    onDrag(change.position)
                }

                change.consume()

                if (change.changedToUpIgnoreConsumed()) break
            }
        }
    }
}

private val WORD_SEPARATORS = setOf(
    ' ', '\t', '\n', '\u00a0',
    '.', ',', ';', ':', '!', '?', '"', '\'', '\u2018', '\u2019', '\u201c', '\u201d', '\u00ab', '\u00bb',
    '(', ')', '[', ']', '{', '}', '<', '>', '\u3008', '\u3009', '-', '_', '/', '\\', '|',
    '@', '#', '$', '%', '^', '&', '*', '+', '=', '~', '`',
)

/** Where a Chinese sentence stops; a Chinese "word" is not delimited by spaces. */
private val SENTENCE_ENDS = setOf(
    '\u3002', '\uff01', '\uff1f', '\uff1b', '\u2026', '\n', '!', '?', ';',
)

/**
 * The range a long press picks: the word around [offset], or the sentence when the
 * character there is CJK — a whole paragraph is too coarse to translate or copy.
 */
internal fun wordRangeAt(text: String, offset: Int): IntRange? {
    if (text.isEmpty()) return null

    val start = offset.coerceIn(0, text.length - 1)
    val char = text[start]

    if (char.isCjk()) {
        return sentenceRangeAt(text, start)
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

private fun sentenceRangeAt(text: String, index: Int): IntRange? {
    val from = (index downTo 0).firstOrNull { text[it] in SENTENCE_ENDS }?.plus(1) ?: 0
    val to = (index until text.length).firstOrNull { text[it] in SENTENCE_ENDS } ?: (text.length - 1)
    val first = (from..to).firstOrNull { !text[it].isWhitespace() } ?: return null
    // The full stop that ends the sentence is not part of what the reader asks for.
    val last = (from..to).lastOrNull { !text[it].isWhitespace() && text[it] !in SENTENCE_ENDS } ?: return null

    return if (first <= last) first..last else null
}

private fun Char.isCjk(): Boolean = this in '\u3400'..'\u4dbf' ||
    this in '\u4e00'..'\u9fff' ||
    this in '\uf900'..'\ufaff'
