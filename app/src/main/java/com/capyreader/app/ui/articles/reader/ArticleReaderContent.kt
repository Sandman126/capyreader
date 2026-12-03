package com.capyreader.app.ui.articles.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.common.AudioEnclosure
import com.capyreader.app.common.asState
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translate.DictionaryEntry
import com.capyreader.app.translate.LocalArticleTranslation
import com.capyreader.app.translate.ObsidianEntry
import com.capyreader.app.translate.ObsidianNoteWriter
import com.capyreader.app.translate.TranslationResultSheet
import com.capyreader.app.translate.TranslationProgress
import com.capyreader.app.translate.SelectionToolbar
import com.capyreader.app.translate.SelectionToolbarHost
import com.capyreader.app.translate.YoudaoDictionary
import com.capyreader.app.translate.searchWeb
import com.jocmp.capy.Article
import com.jocmp.mallet.LinearArticle
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private val MAX_READER_WIDTH = 640.dp
private val TRANSLATE_MENU_ITEM = Any()
private val SEARCH_MENU_ITEM = Any()

@Composable
fun ArticleReaderContent(
    article: Article,
    flattened: LinearArticle?,
    actions: ReaderActions,
    onOpenExternalLink: () -> Unit,
    currentAudioUrl: String?,
    isAudioPlaying: Boolean,
    isAudioBuffering: Boolean,
    onSelectAudio: (audio: AudioEnclosure) -> Unit,
    onPauseAudio: () -> Unit,
    modifier: Modifier = Modifier,
    onElementPositioned: (index: Int, coordinates: LayoutCoordinates) -> Unit = { _, _ -> },
    appPreferences: AppPreferences = koinInject(),
) {
    val readerStyle = LocalReaderStyle.current
    val audioEnclosures = article.enclosures.filter { it.type.startsWith("audio/") }
    val translation = LocalArticleTranslation.current
    val selectionToolbar = remember { SelectionToolbar() }
    val selectionState = remember { SelectionState() }
    val obsidianWriter = koinInject<ObsidianNoteWriter>()
    val youdao = koinInject<YoudaoDictionary>()
    val isTranslationAvailable by appPreferences.translationOptions.enabled.asState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selection by remember { mutableStateOf<SelectionTranslation?>(null) }

    val translateSelection: ((String) -> Unit)? = if (translation != null && isTranslationAvailable) {
        { text ->
            selection = SelectionTranslation(source = text, isLoading = true)

            // The dictionary answers first: a single word or a short phrase comes from
            // Youdao and only what it does not know is handed to the AI endpoint.
            scope.launch {
                val entry = youdao.lookup(text).getOrNull()

                if (entry != null) {
                    selection = selection?.copy(dictionary = entry, isLoading = false)

                    return@launch
                }

                val result = translation.translateNow(text)

                selection = selection?.copy(
                    dictionary = null,
                    translation = result.getOrNull(),
                    error = result.exceptionOrNull()?.message,
                    isLoading = false,
                )
            }
        }
    } else {
        null
    }

    val translateLabel = stringResource(R.string.translation_action_title)
    val searchLabel = stringResource(R.string.selection_search)

    // Android's own selection menu cannot hand the app the selected text, so the reader
    // adds its two actions to that menu and takes the text from the hoisted selection.
    val selectionMenu = Modifier.appendTextContextMenuComponents {
        val selected = selectionState.selectedTexts.joinToString(separator = "\n").trim()

        if (selected.isNotEmpty()) {
            translateSelection?.let { translate ->
                item(TRANSLATE_MENU_ITEM, translateLabel) {
                    close()

                    translate(selected)
                }
            }

            item(SEARCH_MENU_ITEM, searchLabel) {
                close()

                searchWeb(context, selected)
            }
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides selectionToolbar) {
        SelectionContainer(
            selectionState,
            selectionMenu,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .widthIn(max = MAX_READER_WIDTH)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                ) {
                    ArticleHeader(
                        article = article,
                        onOpenLink = onOpenExternalLink,
                    )

                    audioEnclosures.forEach { enclosure ->
                        val isCurrentAudio = currentAudioUrl == enclosure.url.toString()

                        AudioEnclosureCard(
                            article = article,
                            enclosure = enclosure,
                            isPlaying = isAudioPlaying && isCurrentAudio,
                            isBuffering = isAudioBuffering && isCurrentAudio,
                            onPlay = onSelectAudio,
                            onPause = onPauseAudio,
                        )
                    }

                    if (flattened != null) {
                        ProvideTextStyle(
                            readerStyle.bodyTextStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                        ) {
                            ArticleBody(
                                article = flattened,
                                actions = actions,
                                onElementPositioned = onElementPositioned,
                            )
                        }

                        if (flattened.truncated != null) {
                            TruncationNotice(onOpenLink = onOpenExternalLink)
                        }

                        // The end of the text is where the reader notices that the rest is
                        // still being translated, so the spinner belongs under the last line.
                        if (translation != null) {
                            TranslationProgress(
                                translation = translation,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(80.dp))
                }
            }
        }
    }

    SelectionToolbarHost(
        toolbar = selectionToolbar,
        onTranslate = translateSelection,
    )

    selection?.let { state ->
        TranslationResultSheet(
            source = state.source,
            translation = state.translation,
            error = state.error,
            isLoading = state.isLoading,
            dictionary = state.dictionary,
            obsidianMessage = state.obsidianMessageRes?.let { stringResource(it) },
            onAddToObsidian = {
                scope.launch {
                    val messageRes = if (!obsidianWriter.isConfigured()) {
                        R.string.translation_obsidian_not_configured
                    } else {
                        obsidianWriter.append(
                            ObsidianEntry(
                                title = article.title,
                                author = article.author.orEmpty(),
                                url = article.url?.toString().orEmpty(),
                                feed = article.feedName,
                                sourceText = state.source,
                                translation = state.translation
                                    ?: state.dictionary?.toMarkdown()
                                    .orEmpty(),
                            )
                        ).fold(
                            onSuccess = { R.string.translation_obsidian_saved },
                            onFailure = { R.string.translation_obsidian_error },
                        )
                    }

                    selection = selection?.copy(obsidianMessageRes = messageRes)
                }
            },
            onDismiss = { selection = null },
        )
    }
}

private data class SelectionTranslation(
    val source: String,
    val translation: String? = null,
    val error: String? = null,
    val isLoading: Boolean = false,
    val dictionary: DictionaryEntry? = null,
    val obsidianMessageRes: Int? = null,
)

@Composable
private fun TruncationNotice(onOpenLink: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_article_truncated),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onOpenLink) {
                Text(text = stringResource(R.string.reader_open_in_browser))
            }
        }
    }
}
