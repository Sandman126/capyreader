package com.capyreader.app.translate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.capyreader.app.R

/** How far above the bottom edge the bar sits, clear of the navigation gesture area. */
private val ACTION_BAR_OFFSET = 160.dp

/**
 * The Android selection menu is an ActionMode the phone's maker fills with its own
 * entries, so the reader shows this bar on a long press instead.
 */
@Composable
fun SelectionActionBar(
    selectedText: String,
    onTranslate: ((String) -> Unit)?,
    onSelectAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val offset = with(LocalDensity.current) { ACTION_BAR_OFFSET.roundToPx() }
    val translateLabel = stringResource(R.string.translation_action_title)
    val copyLabel = stringResource(R.string.selection_copy)
    val searchLabel = stringResource(R.string.selection_search)
    val selectAllLabel = stringResource(R.string.selection_select_all)

    Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, -offset),
        onDismissRequest = onDismiss,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                if (onTranslate != null && selectedText.isNotEmpty()) {
                    SelectionAction(translateLabel) {
                        onDismiss()

                        onTranslate(selectedText)
                    }
                }

                SelectionAction(copyLabel) {
                    onDismiss()

                    copyToClipboard(context, selectedText)
                }

                SelectionAction(searchLabel) {
                    onDismiss()

                    searchWeb(context, selectedText)
                }

                SelectionAction(selectAllLabel) {
                    onDismiss()

                    onSelectAll()
                }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return

    clipboard.setPrimaryClip(ClipData.newPlainText("Capy", text))
}
