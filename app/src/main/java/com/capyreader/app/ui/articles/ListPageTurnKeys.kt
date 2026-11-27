package com.capyreader.app.ui.articles

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.ui.articles.detail.LocalPageTurnKeys
import com.capyreader.app.ui.articles.reader.PageDirection
import com.capyreader.app.ui.collectChangesWithCurrent
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * Pages the article list with the reader's page turn keys: one screenful per press, scrolled
 * instantly so an e-ink screen refreshes once per page.
 *
 * The list only answers the keys while no article is open. The reader registers the same handler
 * when it shows an article, and the most recently registered handler wins.
 */
@Composable
fun ListPageTurnKeys(
    listState: LazyListState,
    viewportHeight: Dp,
    active: Boolean,
    appPreferences: AppPreferences = koinInject(),
) {
    val enabled by appPreferences.articleListOptions.enablePageTurnKeys.collectChangesWithCurrent()
    val keys = LocalPageTurnKeys.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentState by rememberUpdatedState(listState)
    val currentViewport by rememberUpdatedState(viewportHeight)

    val turn = remember(scope, density) {
        { direction: PageDirection ->
            scope.launch {
                val step = listPageStep(with(density) { currentViewport.roundToPx() })
                val delta = if (direction == PageDirection.FORWARD) step else -step

                if (delta != 0) {
                    currentState.scrollBy(delta.toFloat())
                }
            }
            Unit
        }
    }

    DisposableEffect(keys, enabled, active, turn) {
        if (!enabled || !active) {
            return@DisposableEffect onDispose {}
        }

        val unregister = keys.register(turn)

        onDispose { unregister() }
    }
}

/**
 * Leaves a small overlap between pages, the same way the reader does, so a turn never hides the
 * row that was last visible.
 */
fun listPageStep(viewport: Int): Int {
    return (viewport * LIST_PAGE_PROPORTION).roundToInt()
}

private const val LIST_PAGE_PROPORTION = 0.96f
