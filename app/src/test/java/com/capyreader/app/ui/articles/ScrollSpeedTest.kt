package com.capyreader.app.ui.articles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The article list only translates rows that the reader actually sees, so it needs a
 * cheap way to tell a slow scroll from a fling.
 */
class ScrollSpeedTest {
    @Test
    fun countsAPartlyShownRowAsAFraction() {
        assertEquals(4.0, scrollPosition(firstIndex = 4, firstOffset = 0, firstSize = 200).toDouble(), 0.01)
        assertEquals(5.5, scrollPosition(firstIndex = 5, firstOffset = -100, firstSize = 200).toDouble(), 0.01)
    }

    @Test
    fun dividesTheDistanceByTheElapsedTime() {
        assertEquals(8.0, scrollRowsPerSecond(previous = 2f, current = 10f, elapsedMillis = 1_000).toDouble(), 0.01)
        assertEquals(16.0, scrollRowsPerSecond(previous = 10f, current = 2f, elapsedMillis = 500).toDouble(), 0.01)
    }

    @Test
    fun ignoresSamplesWithoutElapsedTime() {
        assertEquals(0.0, scrollRowsPerSecond(previous = 2f, current = 10f, elapsedMillis = 0).toDouble(), 0.01)
    }

    @Test
    fun separatesASlowScrollFromAFling() {
        // One row per second is reading speed; twenty rows per second is a fling.
        assertTrue(scrollRowsPerSecond(2f, 3f, 1_000) < FAST_SCROLL_ROWS_PER_SECOND)
        assertTrue(scrollRowsPerSecond(2f, 22f, 1_000) >= FAST_SCROLL_ROWS_PER_SECOND)
    }
}
