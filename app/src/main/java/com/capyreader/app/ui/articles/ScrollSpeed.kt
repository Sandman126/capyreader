package com.capyreader.app.ui.articles

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlin.math.abs

/** Rows per second above which a row is flying past instead of being read. */
internal const val FAST_SCROLL_ROWS_PER_SECOND = 6f

/** Top edge of the list in rows, so a half-scrolled row counts as half a row. */
internal fun scrollPosition(firstIndex: Int, firstOffset: Int, firstSize: Int): Float {
    val size = firstSize.coerceAtLeast(1)

    return firstIndex - firstOffset.toFloat() / size
}

internal fun scrollRowsPerSecond(previous: Float, current: Float, elapsedMillis: Long): Float {
    if (elapsedMillis <= 0L) {
        return 0f
    }

    return abs(current - previous) / (elapsedMillis / 1000f)
}

/**
 * Whether the list is scrolling so fast that the rows are only passing by.
 *
 * Translating those rows spends requests on titles nobody read, so the list only asks
 * for a translation when it is scrolling slowly or has come to rest.
 */
@Composable
internal fun rememberFastScroll(
    listState: LazyListState,
    threshold: Float = FAST_SCROLL_ROWS_PER_SECOND,
): State<Boolean> {
    val fast = remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        var previousPosition: Float? = null
        var previousAt = 0L

        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()

            ScrollSample(
                position = first?.let { scrollPosition(it.index, it.offset, it.size) },
                inProgress = listState.isScrollInProgress,
            )
        }.collect { sample ->
            val at = SystemClock.elapsedRealtime()
            val position = sample.position
            val previous = previousPosition

            if (!sample.inProgress || position == null) {
                fast.value = false
            } else if (previous != null) {
                fast.value = scrollRowsPerSecond(previous, position, at - previousAt) >= threshold
            }

            previousPosition = position
            previousAt = at
        }
    }

    return fast
}

private data class ScrollSample(val position: Float?, val inProgress: Boolean)
