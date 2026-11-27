package com.capyreader.app.ui.articles

import org.junit.Assert.assertEquals
import org.junit.Test

class ListPageStepTest {
    @Test
    fun `steps most of a screen per page`() {
        assertEquals(1728, listPageStep(1800))
    }

    @Test
    fun `does not step before the list is measured`() {
        assertEquals(0, listPageStep(0))
    }
}
