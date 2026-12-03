package com.capyreader.app.translate

import android.app.SearchManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.capyreader.app.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The translation state for the reader currently on screen, when there is one. */
val LocalArticleTranslation = staticCompositionLocalOf<ArticleTranslation?> { null }

/**
 * A thin dashed rule between a paragraph and its translation, so the two read as related
 * but distinct blocks.
 */
@Composable
fun TranslationDivider(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp)
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
            ),
        )
    }
}

/** A small spinner with a label while a translation request is on its way. */
@Composable
fun TranslationProgress(translation: ArticleTranslation, modifier: Modifier = Modifier) {
    if (!translation.enabled || !translation.isTranslating) {
        return
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
            text = stringResource(R.string.translation_in_progress),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Replaces the platform selection menu inside the reader so the actions are the ones a
 * reader actually needs: translate, copy, search, select all. Compose never exposes the
 * selected text, so the text actions ask the platform for the copy it would have done and
 * read the result back off the clipboard.
 */
@Stable
class SelectionToolbar : TextToolbar {
    internal var menu by mutableStateOf<Menu?>(null)
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        menu = Menu(rect = rect, copy = onCopyRequested, selectAll = onSelectAllRequested)
    }

    override fun hide() {
        menu = null
    }

    override val status: TextToolbarStatus
        get() = if (menu == null) TextToolbarStatus.Hidden else TextToolbarStatus.Shown

    data class Menu(
        val rect: Rect,
        val copy: (() -> Unit)?,
        val selectAll: (() -> Unit)?,
    )
}

/**
 * The selection menu itself, drawn just above the selected text. [onTranslate] is null
 * when translation is switched off, and the entry is then left out instead of failing.
 */
@Composable
fun SelectionToolbarHost(
    toolbar: SelectionToolbar,
    onTranslate: ((String) -> Unit)?,
) {
    val menu = toolbar.menu ?: return
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val toolbarHeight = with(density) { 44.dp.toPx() }
    val gap = with(density) { 8.dp.toPx() }
    val above = menu.rect.top - toolbarHeight - gap
    val top = if (above > 0f) above else menu.rect.bottom + gap

    Popup(
        offset = IntOffset(
            x = menu.rect.left.roundToInt().coerceAtLeast(0),
            y = top.roundToInt(),
        ),
        onDismissRequest = { toolbar.hide() },
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onTranslate != null) {
                    SelectionAction(label = R.string.translation_action_title) {
                        scope.launch {
                            val text = captureSelectedText(clipboard, context, menu.copy)

                            toolbar.hide()

                            if (text != null) {
                                onTranslate(text)
                            }
                        }
                    }
                }

                SelectionAction(label = R.string.selection_copy) {
                    menu.copy?.invoke()

                    toolbar.hide()
                }

                SelectionAction(label = R.string.selection_search) {
                    scope.launch {
                        val text = captureSelectedText(clipboard, context, menu.copy)

                        toolbar.hide()

                        if (text != null) {
                            searchWeb(context, text)
                        }
                    }
                }

                SelectionAction(label = R.string.selection_select_all) {
                    menu.selectAll?.invoke()
                }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: Int, onClick: () -> Unit) {
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

internal fun searchWeb(context: Context, text: String) {
    val query = text.take(MAX_SEARCH_LENGTH)
    val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)

    runCatching { context.startActivity(intent) }.recoverCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private const val MAX_SEARCH_LENGTH = 200

private suspend fun captureSelectedText(
    clipboard: Clipboard,
    context: Context,
    copy: (() -> Unit)?,
): String? {
    if (copy == null) {
        return null
    }

    val previous = runCatching { clipboard.getClipEntry() }.getOrNull()

    copy()

    delay(80)

    val captured = runCatching {
        clipboard.getClipEntry()?.clipData?.let(::clipText)
    }.getOrNull()

    if (previous != null) {
        runCatching { clipboard.setClipEntry(previous) }
    }

    return captured?.trim()?.takeIf { it.isNotEmpty() }
}

private fun clipText(data: ClipData): String? {
    if (data.itemCount == 0) {
        return null
    }

    val item = data.getItemAt(0)

    return item.text?.toString() ?: item.uri?.toString()
}

/**
 * The dictionary answer for a looked up word: phonetic, meanings and common phrases, with
 * the recorded pronunciation when the dictionary has one.
 */
@Composable
fun DictionaryBlock(entry: DictionaryEntry, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            entry.phonetic?.let { phonetic ->
                Text(
                    text = phonetic,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            entry.audioURL?.let { url ->
                IconButton(
                    onClick = { playDictionaryAudio(context, url) },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        entry.senses.forEach { sense ->
            Text(text = sense, style = MaterialTheme.typography.bodyMedium)
        }

        if (entry.phrases.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))

            entry.phrases.forEach { phrase ->
                Row {
                    Text(text = phrase.text, style = MaterialTheme.typography.bodySmall)

                    if (phrase.translation.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = phrase.translation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Youdao serves a recorded voice as mp3, so the system player is all we need. */
internal fun playDictionaryAudio(context: Context, url: String) {
    runCatching {
        val attributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()

        MediaPlayer().apply {
            setAudioAttributes(attributes)
            setDataSource(url)
            setOnPreparedListener { it.start() }
            setOnCompletionListener { it.release() }
            setOnErrorListener { player, _, _ ->
                player.release()
                true
            }
            prepareAsync()
        }
    }
}

/**
 * Result window for a translated selection, with a one tap save into the user's
 * Obsidian vault.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationResultSheet(
    source: String,
    translation: String?,
    error: String?,
    isLoading: Boolean,
    dictionary: DictionaryEntry? = null,
    obsidianMessage: String?,
    onAddToObsidian: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.translation_sheet_title),
                style = MaterialTheme.typography.titleMedium,
            )

            Text(
                text = source,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            HorizontalDivider()

            if (dictionary != null) {
                Text(
                    text = stringResource(R.string.translation_dictionary_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                DictionaryBlock(entry = dictionary)
            }

            // The dictionary answers first and the endpoint is only asked for what it does
            // not know, so the two never appear together in practice.
            if (dictionary != null && (isLoading || error != null || translation != null)) {
                TranslationDivider()
            }

            when {
                isLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.translation_loading),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                error != null -> Text(
                    text = "${stringResource(R.string.translation_error)}: $error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )

                translation != null -> Text(
                    text = translation,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            if ((translation != null || dictionary != null) && !isLoading) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(onClick = onAddToObsidian) {
                    Text(text = stringResource(R.string.translation_add_to_obsidian))
                }
            }

            if (obsidianMessage != null) {
                Text(
                    text = obsidianMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
