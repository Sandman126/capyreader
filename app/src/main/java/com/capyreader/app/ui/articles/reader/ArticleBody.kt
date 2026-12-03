package com.capyreader.app.ui.articles.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.capyreader.app.translate.LocalArticleTranslation
import com.capyreader.app.translate.TranslationDivider
import com.jocmp.mallet.LinearArticle
import com.jocmp.mallet.LinearElement
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextBlockStyle

/**
 * Paragraphs shorter than this are usually captions, bylines or single words, which
 * translate poorly and cost a request each.
 */
private const val MIN_TRANSLATABLE_LENGTH = 8

@Composable
fun ArticleBody(
    article: LinearArticle,
    actions: ReaderActions,
    modifier: Modifier = Modifier,
    onElementPositioned: (index: Int, coordinates: LayoutCoordinates) -> Unit = { _, _ -> },
) {
    val translation = LocalArticleTranslation.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val laidOut = remember { mutableMapOf<Int, LayoutCoordinates>() }

    // Toggling translation on does not move anything, so the layout callback may not run
    // again; report what was already measured so the first screen fills in immediately.
    LaunchedEffect(translation?.enabled, windowHeight) {
        if (translation?.enabled != true) {
            return@LaunchedEffect
        }

        article.elements.forEachIndexed { index, element ->
            val text = element.translatableText() ?: return@forEachIndexed
            val coordinates = laidOut[index] ?: return@forEachIndexed

            if (coordinates.isOnScreen(windowHeight)) {
                translation.reportVisible(
                    listOfNotNull(text, article.elements.getOrNull(index + 1)?.translatableText())
                )
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(paragraphSpacing()),
        modifier = modifier.fillMaxWidth(),
    ) {
        article.elements.forEachIndexed { index, element ->
            val sourceText = element.translatableText()
            // Translate one paragraph past the screen too, so a scroll lands on text that
            // is already translated rather than on a blank slot.
            val nextText = article.elements.getOrNull(index + 1)?.translatableText()

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates ->
                            onElementPositioned(index, coordinates)

                            laidOut[index] = coordinates

                            if (translation != null && coordinates.isOnScreen(windowHeight)) {
                                translation.reportVisible(listOfNotNull(sourceText, nextText))
                            }
                        }
                ) {
                    CompositionLocalProvider(LocalParagraphIndex provides index) {
                        ArticleElement(
                            element = element,
                            idToIndex = article.idToIndex,
                            actions = actions,
                            allowHorizontalScroll = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (translation != null && sourceText != null) {
                    ParagraphTranslation(text = translation.translation(sourceText))
                }
            }
        }
    }
}

/**
 * The translation of a paragraph, rendered directly beneath the original so the two
 * stay together while reading, with a dashed rule marking where one ends and the other
 * begins.
 */
@Composable
private fun ParagraphTranslation(text: String?) {
    if (text.isNullOrBlank()) {
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        TranslationDivider()

        Text(
            text = text,
            style = LocalReaderStyle.current.bodyTextStyle.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun LinearElement.translatableText(): String? {
    val text = this as? LinearText ?: return null

    if (text.blockStyle != LinearTextBlockStyle.TEXT) {
        return null
    }

    return text.text.trim().takeIf { it.length >= MIN_TRANSLATABLE_LENGTH }
}

private fun LayoutCoordinates.isOnScreen(windowHeight: Int): Boolean {
    if (!isAttached) {
        return false
    }

    val top = positionInWindow().y
    val bottom = top + size.height

    return bottom > 0f && top < windowHeight.toFloat()
}
