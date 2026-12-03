package com.capyreader.app.ui.articles.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionTextTest {
    private val source = "the coverage is  thin  and the rest follows"
    private val owner = Any()

    private fun selectionOf(text: String): TextSelection {
        val start = source.indexOf(text)

        return TextSelection(owner = owner, range = start..(start + text.length - 1), source = source)
    }

    @Test
    fun dropsTheTrailingSpacesAFingerEndedOn() {
        val selection = selectionOf("thin  ")

        assertEquals("thin", selection.text)
    }

    @Test
    fun dropsTheSpacesAroundASelection() {
        val selection = selectionOf("  thin  ")

        assertEquals("thin", selection.text)
    }

    @Test
    fun keepsTheSpacesInsideASelection() {
        val selection = selectionOf("coverage is  thin")

        assertEquals("coverage is  thin", selection.text)
    }

    @Test
    fun keepsAWhitespaceOnlySourceIntact() {
        val text = "   "

        val selection = TextSelection(owner = owner, range = 0..2, source = text)

        assertEquals("", selection.text)
    }
}
