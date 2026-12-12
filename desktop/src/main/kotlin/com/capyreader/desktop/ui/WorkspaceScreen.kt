package com.capyreader.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.capyreader.desktop.DesktopTranslator
import com.jocmp.capy.Account
import com.jocmp.capy.Article
import com.jocmp.capy.ArticleStatus
import com.jocmp.capy.articles.SortOrder
import com.jocmp.capy.persistence.ArticleRecords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter

@Composable
fun WorkspaceScreen(
    account: Account,
    translator: DesktopTranslator,
    onSignOut: () -> Unit,
) {
    var articles by remember(account.id) { mutableStateOf<List<Article>>(emptyList()) }
    var loading by remember(account.id) { mutableStateOf(true) }
    var error by remember(account.id) { mutableStateOf<String?>(null) }
    var selected by remember(account.id) { mutableStateOf<Article?>(null) }
    var reloadKey by remember(account.id) { mutableIntStateOf(0) }

    LaunchedEffect(account.id, reloadKey) {
        loading = true
        error = null

        val result = withContext(Dispatchers.IO) {
            runCatching { account.refresh() }

            runCatching {
                ArticleRecords(account.database)
                    .byStatus
                    .all(
                        status = ArticleStatus.UNREAD,
                        limit = 200,
                        offset = 0,
                        sortOrder = SortOrder.NEWEST_FIRST,
                    )
                    .executeAsList()
            }
        }

        result
            .onSuccess { loaded -> articles = loaded }
            .onFailure { throwable -> error = throwable.message ?: "Could not load articles" }

        loading = false
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Unread · ${articles.size}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { reloadKey += 1 }, enabled = !loading) {
                    Text("Refresh")
                }
                TextButton(onClick = onSignOut) {
                    Text("Sign out")
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).width(28.dp).height(28.dp),
                        strokeWidth = 2.dp,
                    )

                    error != null -> Text(
                        text = error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )

                    articles.isEmpty() -> Text(
                        text = "No unread articles",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    else -> LazyColumn {
                        items(articles, key = { it.id }) { article ->
                            ArticleRow(
                                article = article,
                                selected = article.id == selected?.id,
                                onClick = { selected = article },
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant),
        )

        Box(modifier = Modifier.fillMaxSize()) {
            val current = selected

            if (current == null) {
                Text(
                    text = "Select an article",
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                ReaderScreen(article = current, translator = translator)
            }
        }
    }
}

@Composable
private fun ArticleRow(
    article: Article,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = article.title,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${article.feedName} · ${article.publishedAt.format(dateFormat)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm")
