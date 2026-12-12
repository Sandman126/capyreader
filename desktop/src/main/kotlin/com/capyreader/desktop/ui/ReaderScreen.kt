package com.capyreader.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.capyreader.desktop.DesktopTranslator
import com.jocmp.capy.Article
import com.jocmp.capy.articles.flatten
import com.jocmp.mallet.LinearArticle
import com.jocmp.mallet.LinearBlockQuote
import com.jocmp.mallet.LinearElement
import com.jocmp.mallet.LinearImage
import com.jocmp.mallet.LinearListItem
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextBlockStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReaderScreen(article: Article, translator: DesktopTranslator) {
    var flattened by remember(article.id) { mutableStateOf<LinearArticle?>(null) }
    var translations by remember(article.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var titleTranslation by remember(article.id) { mutableStateOf<String?>(null) }
    var translating by remember(article.id) { mutableStateOf(false) }
    var translationOn by remember(article.id) { mutableStateOf(false) }
    var translationError by remember(article.id) { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(article.id) {
        flattened = withContext(Dispatchers.IO) { article.flatten() }
    }

    val target = flattened

    fun startTranslation(linear: LinearArticle) {
        if (translating) {
            return
        }

        translating = true
        translationError = null

        scope.launch {
            translator.translate(listOf(article.title))
                .onSuccess { results -> titleTranslation = results.firstOrNull() }
                .onFailure { throwable -> translationError = throwable.message ?: "Translation failed" }

            val textIndices = linear.elements.indices.filter { index ->
                val element = linear.elements[index]
                element is LinearText && element.blockStyle == LinearTextBlockStyle.TEXT
            }

            textIndices.chunked(25).forEach { chunk ->
                val texts = chunk.map { index -> (linear.elements[index] as LinearText).text }

                translator.translate(texts)
                    .onSuccess { results -> translations = translations + chunk.zip(results) }
                    .onFailure { throwable ->
                        translationError = throwable.message ?: "Translation failed"
                    }
            }

            translating = false
            translationOn = translationError == null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("翻译", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = translationOn,
                enabled = !translating,
                onCheckedChange = { checked ->
                    translationOn = checked

                    when {
                        !checked -> {
                            translations = emptyMap()
                            titleTranslation = null
                            translationError = null
                        }

                        target != null -> startTranslation(target)
                    }
                },
            )

            if (translating) {
                CircularProgressIndicator(modifier = Modifier.width(16.dp).height(16.dp), strokeWidth = 2.dp)
                Text("Translating…", style = MaterialTheme.typography.bodySmall)
            }

            translationError?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        if (target == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(48.dp).width(28.dp).height(28.dp),
                strokeWidth = 2.dp,
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 16.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(text = article.title, style = MaterialTheme.typography.headlineMedium)
            }

            titleTranslation?.let { translated ->
                item {
                    Text(
                        text = translated,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Text(
                    text = "${article.feedName} · ${article.publishedAt.toLocalDate()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            itemsIndexed(target.elements) { index, element ->
                ElementView(element = element, translation = translations[index])
            }
        }
    }
}

@Composable
private fun ElementView(element: LinearElement, translation: String?) {
    when (element) {
        is LinearText -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val style = when (element.blockStyle) {
                LinearTextBlockStyle.CODE_BLOCK,
                LinearTextBlockStyle.PRE_FORMATTED,
                -> MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

                LinearTextBlockStyle.TEXT -> MaterialTheme.typography.bodyLarge
            }

            Text(text = element.text, style = style)

            translation?.let { translated ->
                Text(
                    text = translated,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is LinearBlockQuote -> Row {
            Spacer(
                Modifier
                    .width(3.dp)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Column(
                modifier = Modifier.padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                element.content.forEach { child -> ElementView(child, null) }
            }
        }

        is LinearListItem -> Row(verticalAlignment = Alignment.Top) {
            Text(
                text = element.orderedIndex?.let { "$it." } ?: "•",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(end = 8.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                element.content.forEach { child -> ElementView(child, null) }
            }
        }

        is LinearImage -> Text(
            text = "[图片] ${element.sources.firstOrNull()?.imgUri.orEmpty()}",
            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        else -> Text(
            text = "[${element::class.simpleName}]",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
