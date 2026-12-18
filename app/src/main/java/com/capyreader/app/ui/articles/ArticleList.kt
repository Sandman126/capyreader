package com.capyreader.app.ui.articles

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.capyreader.app.R
import com.capyreader.app.common.asState
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translate.ArticleTranslation
import com.capyreader.app.ui.isSinglePane
import com.jocmp.capy.Article
import com.jocmp.capy.MarkRead
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.time.LocalDateTime

@Composable
fun ArticleList(
    articles: LazyPagingItems<Article>,
    onSelect: (article: Article) -> Unit,
    selectedArticleKey: String?,
    listState: LazyListState,
    onMarkAllRead: (range: MarkRead) -> Unit = {},
    enableMarkReadOnScroll: Boolean = false,
    dimReadArticles: Boolean = true,
    showNewArticles: Boolean = false,
    scrollToTop: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
) {
    val translation = koinInject<ArticleTranslation>()
    val isFastScroll by rememberFastScroll(listState)
    val articleOptions = rememberArticleOptions().copy(
        dim = dimReadArticles,
        titleTranslation = translation::translation,
    )
    val currentTime = rememberCurrentTime()
    val localDensity = LocalDensity.current
    var listHeight by remember { mutableStateOf(0.dp) }

    // A fling throws rows past faster than the reader can read them, so only the rows
    // where the scroll slows down or stops are worth translating. Anything already
    // queued when the fling starts is dropped on the floor.
    LaunchedEffect(isFastScroll) {
        if (isFastScroll) {
            translation.discardQueued()
        }
    }

    // Re-check the screen on every slow scroll: a phrase whose request failed, or that
    // was dropped because the queue was full, is asked for again instead of being treated
    // as done because it once scrolled by. Restarting on the speed gate also means the
    // rows under the stopped scroll are asked for as soon as the list comes to rest.
    LaunchedEffect(listState, translation.enabled, isFastScroll) {
        if (!translation.enabled || isFastScroll) return@LaunchedEffect

        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.map { it.index to it.offset }
        }.collect {
            translation.reportVisible(
                listState.layoutInfo.visibleItemsInfo
                    .mapNotNull { item -> articles.itemSnapshotList.getOrNull(item.index)?.title }
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        ListPageTurnKeys(
            listState = listState,
            viewportHeight = listHeight,
            active = selectedArticleKey == null,
        )

        key(listState) {
            ArticleListScrollbar(listState = listState) {
                LazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coordinates ->
                            listHeight = with(localDensity) { coordinates.size.height.toDp() }
                        }
                ) {
                    items(count = articles.itemCount, key = articles.itemKey { it.id }) { index ->
                        val item = articles[index]

                        Box(Modifier.animateItem()) {
                            if (item == null) {
                                PlaceholderArticleRow(articleOptions.imagePreview)
                            } else {
                                val nextTitle = articles.itemSnapshotList.getOrNull(index + 1)?.title

                                // A row is only composed once it is on screen, so asking from
                                // the row keeps the work on what the reader can see and, unlike
                                // watching the list layout, it also fires when the list is
                                // refilled by a feed switch at the same scroll position. The row
                                // after this one comes along so a scroll lands on a translated
                                // title instead of a blank one. Rows that fly past during a fling
                                // wait for the list to slow down instead.
                                LaunchedEffect(item.id, translation.enabled, nextTitle, isFastScroll) {
                                    if (!isFastScroll) {
                                        translation.reportVisible(listOfNotNull(item.title, nextTitle))
                                    }
                                }

                                ArticleRow(
                                    article = item,
                                    index = index,
                                    selected = selectedArticleKey == item.id,
                                    onSelect = {
                                        onSelect(item)
                                    },
                                    onMarkAllRead = onMarkAllRead,
                                    currentTime = currentTime,
                                    options = articleOptions
                                )
                            }
                        }
                    }

                    if (enableMarkReadOnScroll && articles.itemCount > 0) {
                        item {
                            FeedOverScrollBox(height = listHeight)
                        }
                    } else {
                        item {
                            Spacer(Modifier.height(120.dp))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showNewArticles,
            enter = slideInVertically(animationSpec = motionScheme.defaultSpatialSpec()) { -it } +
                fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
            exit = slideOutVertically(animationSpec = motionScheme.fastSpatialSpec()) { -it } +
                fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
        ) {
            NewArticlesButton(onClick = scrollToTop)
        }
    }
}

/**
 * In a two-pane layout the list stays beside the reader, so keep the selected article in view
 * (e.g. when stepping next/previous) by scrolling to it when it isn't already visible.
 */
@Composable
fun ScrollToSelectedArticleEffect(
    selectedArticleKey: String?,
    articles: LazyPagingItems<Article>,
    listState: LazyListState,
) {
    val isSinglePane = isSinglePane()

    LaunchedEffect(selectedArticleKey, isSinglePane, articles.itemCount) {
        if (isSinglePane) return@LaunchedEffect
        val id = selectedArticleKey ?: return@LaunchedEffect
        val index = articles.itemSnapshotList.indexOfFirst { it?.id == id }
        if (index > -1 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.animateScrollToItem(index)
        }
    }
}

@Composable
fun FeedOverScrollBox(height: Dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Text(
            stringResource(R.string.end_of_feed_text),
            fontStyle = FontStyle.Italic,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
    }
}

@Composable
fun rememberCurrentTime(): LocalDateTime {
    var currentTime by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalDateTime.now()
            delay(30 * 60 * 1_000)
        }
    }

    return currentTime
}

@Composable
fun rememberArticleOptions(appPreferences: AppPreferences = koinInject()): ArticleRowOptions {
    val options = appPreferences.articleListOptions
    val showSummary by options.showSummary.asState()
    val showIcon by options.showFeedIcons.asState()
    val showFeedName by options.showFeedName.asState()
    val imagePreview by options.imagePreview.asState()
    val fontScale by options.fontScale.asState()
    val shortenTitles by options.shortenTitles.asState()
    val accentColors by appPreferences.accentColors.asState()

    return ArticleRowOptions(
        showSummary = showSummary,
        showIcon = showIcon,
        showFeedName = showFeedName,
        imagePreview = imagePreview,
        fontScale = fontScale,
        shortenTitles = shortenTitles,
        accentColors = accentColors,
    )
}
