package com.capyreader.app.ui.articles.reader

import com.jocmp.mallet.LinearMath
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextBlockStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslatableTextTest {
    @Test
    fun `returns the trimmed text of a paragraph`() {
        val text = paragraph("  A long enough paragraph of body text.  ")

        assertEquals("A long enough paragraph of body text.", text.translatableText())
    }

    @Test
    fun `skips text that is too short to translate`() {
        assertNull(paragraph("2026").translatableText())
    }

    @Test
    fun `skips pre-formatted and code blocks`() {
        val code = LinearText(
            ids = emptySet(),
            text = "val answer = fortyTwo()",
            annotations = emptyList(),
            blockStyle = LinearTextBlockStyle.CODE_BLOCK,
        )

        assertNull(code.translatableText())
    }

    @Test
    fun `skips elements that are not text`() {
        assertNull(LinearMath(ids = emptySet(), tex = "e^{i\\pi}").translatableText())
    }

    private fun paragraph(text: String) = LinearText(
        ids = emptySet(),
        text = text,
        annotations = emptyList(),
        blockStyle = LinearTextBlockStyle.TEXT,
    )
}
