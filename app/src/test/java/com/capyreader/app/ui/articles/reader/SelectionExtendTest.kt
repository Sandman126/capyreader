package com.capyreader.app.ui.articles.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionExtendTest {
    private val text = "The quick brown fox jumps over the lazy dog"
    private val layout = Any()
    private val otherLayout = Any()
    private val state = TextSelectionState(onTranslate = null)

    private fun selected(): String {
        val selection = state.selection!!

        return selection.text
    }

    private fun selectQuick() {
        val start = text.indexOf("quick")
        val end = start + "quick".length - 1

        state.select(owner = layout, source = text, range = start..end)
    }

    @Test
    fun growsTheSelectionToTheRightWhileTheFingerTravels() {
        selectQuick()

        state.extend(owner = layout, offset = text.indexOf("brown") + 4)

        assertEquals("quick brown", selected())
    }

    @Test
    fun growsTheSelectionToTheLeftWhileTheFingerTravels() {
        selectQuick()

        state.extend(owner = layout, offset = text.indexOf("The"))

        assertEquals("The quick", selected())
    }

    @Test
    fun keepsTheWordWhenTheFingerStaysInsideIt() {
        selectQuick()

        state.extend(owner = layout, offset = text.indexOf("quick") + 2)

        assertEquals("quick", selected())
    }

    @Test
    fun ignoresADragFromAnotherText() {
        selectQuick()

        state.extend(owner = otherLayout, offset = text.lastIndex)

        assertEquals("quick", selected())
    }

    @Test
    fun dragsTheLeadingHandleByOneCharacter() {
        selectQuick()

        state.dragStart(owner = layout, offset = text.indexOf("uick"))

        assertEquals("uick", selected())
    }

    @Test
    fun dragsTheTrailingHandleByOneCharacter() {
        selectQuick()

        state.dragEnd(owner = layout, offset = text.indexOf("quic") + 3)

        assertEquals("quic", selected())
    }

    @Test
    fun swapsTheEndsWhenAHandleIsPulledPastTheOther() {
        selectQuick()

        state.dragEnd(owner = layout, offset = 2)

        // The trailing handle became the leading end, so the range runs from 2 to 4.
        assertEquals(2..4, state.selection!!.range)
    }
}
