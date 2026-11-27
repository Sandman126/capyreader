package com.capyreader.app.ui.articles

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.common.asState
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translate.ArticleTranslation
import com.capyreader.app.ui.components.ToolbarTooltip
import org.koin.compose.koinInject

/**
 * Toolbar toggle for translating what is on screen. Shared by the article list and the
 * reader so both surfaces read the same state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateToggleButton(
    translation: ArticleTranslation,
    modifier: Modifier = Modifier,
    appPreferences: AppPreferences = koinInject(),
) {
    val enabled = translation.enabled
    val isTranslationAvailable by appPreferences.translationOptions.enabled.asState()

    LaunchedEffect(isTranslationAvailable) {
        if (!isTranslationAvailable) {
            translation.updateEnabled(false)
        }
    }

    if (!isTranslationAvailable) {
        return
    }

    ToolbarTooltip(
        message = stringResource(
            if (enabled) R.string.translation_toggle_on else R.string.translation_toggle_off
        )
    ) {
        IconButton(
            onClick = translation::toggle,
            modifier = modifier,
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = stringResource(R.string.translation_action_title),
                tint = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
