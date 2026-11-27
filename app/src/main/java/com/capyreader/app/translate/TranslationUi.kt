package com.capyreader.app.translate

import android.content.ClipData
import android.content.Context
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
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.capyreader.app.R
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
 * Wraps the platform selection toolbar so a translate action can sit next to the usual
 * copy/paste menu. The platform menu still shows; this only adds one more button.
 */
@Stable
class TranslationSelectionToolbar(private val delegate: TextToolbar) : TextToolbar {
    internal var selection by mutableStateOf<Selection?>(null)
        private set

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        selection = Selection(rect = rect, copy = onCopyRequested)

        delegate.showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested)
    }

    override fun hide() {
        selection = null

        delegate.hide()
    }

    override val status: TextToolbarStatus
        get() = delegate.status

    data class Selection(val rect: Rect, val copy: (() -> Unit)?)
}

/**
 * The translate chip shown while text is selected. The selected text itself is not
 * exposed by Compose, so the chip asks the platform for the same copy the menu would
 * perform and reads it back from the clipboard, restoring what was there before.
 */
@Composable
fun TranslationSelectionChip(
    toolbar: TranslationSelectionToolbar,
    onTranslate: (String) -> Unit,
) {
    val selection = toolbar.selection ?: return
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, -160),
        onDismissRequest = { toolbar.hide() },
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable {
                        scope.launch {
                            val text = captureSelectedText(clipboard, context, selection.copy)

                            toolbar.hide()

                            if (text != null) {
                                onTranslate(text)
                            }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.translation_action_title),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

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

                else -> Text(
                    text = translation.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            if (translation != null && !isLoading) {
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
