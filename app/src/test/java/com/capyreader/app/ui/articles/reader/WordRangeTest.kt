package com.capyreader.app.ui.articles.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordRangeTest {
    @Test
    fun takesTheWordAroundTheOffset() {
        val text = "The quick brown fox jumps"

        val range = wordRangeAt(text = text, offset = 6)

        assertEquals("quick", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun keepsPunctuationOutOfTheWord() {
        val text = "He said, \"never again.\""

        val range = wordRangeAt(text = text, offset = 10)

        assertEquals("never", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun takesTheWordBeforeAPressOnAPunctuationMark() {
        val text = "He said, \"never again.\""

        val range = wordRangeAt(text = text, offset = 7)

        assertEquals("said", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun takesTheWordBeforeAPressOnASpace() {
        val text = "quick brown"

        val range = wordRangeAt(text = text, offset = 5)

        assertEquals("quick", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun takesTheWholeParagraphForChinese() {
        val text = "这是 一段 中文 文字"

        val range = wordRangeAt(text = text, offset = 3)

        assertEquals(text, text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun clampsAnOffsetPastTheEnd() {
        val text = "word"

        val range = wordRangeAt(text = text, offset = 99)

        assertEquals("word", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun givesNothingForTextWithoutLetters() {
        assertNull(wordRangeAt(text = "", offset = 0))
        assertNull(wordRangeAt(text = "  ", offset = 0))
        assertNull(wordRangeAt(text = "---", offset = 1))
    }

    @Test
    fun picksTheSentenceAroundAChineseOffset() {
        val text = "第一句话。第二句话。第三句"

        val range = wordRangeAt(text = text, offset = 7)

        assertEquals("第二句话", text.substring(range!!.first, range.last + 1))
    }

    @Test
    fun picksTheFirstSentenceWhenPressedInsideIt() {
        val text = "风停了。雨也停了。"

        val range = wordRangeAt(text = text, offset = 1)

        assertEquals("风停了", text.substring(range!!.first, range.last + 1))
    }
}
