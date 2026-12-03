package com.capyreader.app.ui.settings.panels

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import com.capyreader.app.R
import com.capyreader.app.common.RowItem
import com.capyreader.app.ui.components.DialogCard
import com.capyreader.app.ui.components.TextSwitch
import org.koin.androidx.compose.koinViewModel

@Composable
fun TranslationEnabledRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    RowItem {
        TextSwitch(
            onCheckedChange = viewModel::updateEnabled,
            checked = viewModel.enabled,
            title = stringResource(R.string.settings_translation_enabled_title),
            subtitle = stringResource(R.string.settings_translation_enabled_subtitle),
        )
    }
}

@Composable
fun TranslationEndpointRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_translation_endpoint_title,
        hint = R.string.settings_translation_endpoint_hint,
        value = viewModel.endpoint,
        onSave = viewModel::updateEndpoint,
    )
}

@Composable
fun TranslationApiKeyRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_translation_api_key_title,
        hint = R.string.settings_translation_api_key_hint,
        value = viewModel.apiKey,
        masked = true,
        onSave = viewModel::updateApiKey,
    )
}

@Composable
fun TranslationPromptRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_translation_prompt_title,
        hint = R.string.settings_translation_prompt_hint,
        value = viewModel.prompt,
        lines = 8,
        onSave = viewModel::updatePrompt,
    )
}

@Composable
fun TranslationSelectionPromptRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_translation_selection_prompt_title,
        hint = R.string.settings_translation_selection_prompt_hint,
        value = viewModel.selectionPrompt,
        lines = 6,
        onSave = viewModel::updateSelectionPrompt,
    )
}

@Composable
fun TranslationModelRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    var isOpen by remember { mutableStateOf(false) }

    RowItem {
        ListItem(
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier.clickable { isOpen = true },
            headlineContent = {
                Text(stringResource(R.string.settings_translation_model_title))
            },
            supportingContent = {
                Text(
                    text = viewModel.model.ifBlank {
                        stringResource(R.string.settings_translation_not_set)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }

    if (isOpen) {
        ModelDialog(
            selected = viewModel.model,
            models = viewModel.models,
            isLoading = viewModel.isRefreshingModels,
            error = viewModel.modelsError,
            onSelect = viewModel::updateModel,
            onRefresh = viewModel::refreshModels,
            onDismiss = { isOpen = false },
        )
    }
}

@Composable
fun ObsidianFolderRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) {
            return@rememberLauncherForActivityResult
        }

        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }

        viewModel.updateObsidianFolder(uri.toString())
    }

    RowItem {
        ListItem(
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier.clickable { launcher.launch(null) },
            headlineContent = {
                Text(stringResource(R.string.settings_obsidian_folder_title))
            },
            supportingContent = {
                Text(
                    text = viewModel.obsidianFolder.folderTitle().ifBlank {
                        stringResource(R.string.settings_translation_not_set)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

@Composable
fun ObsidianNotePathRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_obsidian_note_path_title,
        hint = R.string.settings_obsidian_note_path_hint,
        value = viewModel.notePath,
        onSave = viewModel::updateNotePath,
    )
}

@Composable
fun ObsidianPromptRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_obsidian_prompt_title,
        hint = R.string.settings_obsidian_prompt_hint,
        value = viewModel.obsidianPrompt,
        lines = 8,
        onSave = viewModel::updateObsidianPrompt,
    )
}

@Composable
fun ObsidianTemplateRow(viewModel: TranslationSettingsViewModel = koinViewModel()) {
    SettingsTextRow(
        label = R.string.settings_obsidian_template_title,
        hint = R.string.settings_obsidian_template_hint,
        value = viewModel.template,
        lines = 10,
        onSave = viewModel::updateTemplate,
    )
}

@Composable
private fun SettingsTextRow(
    @StringRes label: Int,
    @StringRes hint: Int,
    value: String,
    masked: Boolean = false,
    lines: Int = 1,
    onSave: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }

    RowItem {
        ListItem(
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier.clickable { isOpen = true },
            headlineContent = { Text(stringResource(label)) },
            supportingContent = {
                Text(
                    text = value.displayValue(masked),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }

    if (isOpen) {
        TranslationTextDialog(
            title = stringResource(label),
            hint = stringResource(hint),
            value = value,
            masked = masked,
            lines = lines,
            onSave = onSave,
            onDismiss = { isOpen = false },
        )
    }
}

@Composable
private fun TranslationTextDialog(
    title: String,
    hint: String,
    value: String,
    masked: Boolean,
    lines: Int,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(value) }

    Dialog(onDismissRequest = onDismiss) {
        DialogCard {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall)

                Text(hint, style = MaterialTheme.typography.bodyMedium)

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = lines <= 1,
                    minLines = if (lines > 1) 4 else 1,
                    maxLines = lines.coerceAtLeast(1) * 2,
                    visualTransformation = if (masked) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                    TextButton(
                        onClick = {
                            onSave(draft.trim())
                            onDismiss()
                        }
                    ) {
                        Text(stringResource(R.string.settings_translation_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelDialog(
    selected: String,
    models: List<String>,
    isLoading: Boolean,
    error: String?,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DialogCard {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_translation_model_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                    ) {
                        Text(stringResource(R.string.settings_translation_refresh_models))
                    }

                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }

                if (models.isEmpty() && !isLoading && error == null) {
                    Text(
                        text = stringResource(R.string.settings_translation_no_models),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }

                models.forEach { model ->
                    val isSelected = model == selected

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelect(model)
                                    onDismiss()
                                },
                            )
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Text(
                            text = model,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }

                HorizontalDivider(Modifier.padding(top = 8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 16.dp, top = 8.dp),
                ) {
                    Text(stringResource(R.string.settings_translation_close))
                }
            }
        }
    }
}

private fun String.displayValue(masked: Boolean): String {
    if (isBlank()) {
        return ""
    }

    if (!masked) {
        return this
    }

    return "••••" + takeLast(4)
}

internal fun String.folderTitle(): String {
    if (isBlank()) {
        return ""
    }

    val path = runCatching { toUri().path }.getOrNull().orEmpty()
    val segment = path.trimEnd('/').substringAfterLast('/').substringAfter(':')

    return segment.ifBlank { this }
}
