package com.capyreader.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translate.ArticleTranslation
import com.capyreader.app.translate.DictionaryEntry
import com.capyreader.app.translate.ObsidianNoteWriter
import com.capyreader.app.translate.SelectionClip
import com.capyreader.app.translate.TranslationResultSheet
import com.capyreader.app.translate.YoudaoDictionary
import com.capyreader.app.translate.buildClipVars
import com.capyreader.app.common.toast
import com.capyreader.app.ui.theme.CapyTheme
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject

/**
 * Answers ACTION_PROCESS_TEXT, so the system selection menu offers "Translate" next to
 * its own entries. Nothing is drawn until the reader picks it, and what it shows is the
 * same result window the app uses everywhere else.
 */
class TranslateSelectionActivity : BaseActivity() {
    val appPreferences by inject<AppPreferences>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val text = intent.selectedText()

        if (text.isNullOrBlank()) {
            finish()
            return
        }

        if (!appPreferences.translationOptions.enabled.get()) {
            toast(R.string.translation_disabled)
            finish()
            return
        }

        setContent {
            CapyTheme(appPreferences) {
                TranslateSelectionSheet(text = text, onDismiss = { finish() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        finish()
    }
}

private fun Intent.selectedText(): String? {
    val text = getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
        ?: getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT_READONLY)

    return text?.toString()?.trim()
}

private data class SelectionSheetState(
    val source: String,
    val translation: String? = null,
    val error: String? = null,
    val isLoading: Boolean = false,
    val dictionary: DictionaryEntry? = null,
    val obsidianMessageRes: Int? = null,
)

@Composable
private fun TranslateSelectionSheet(text: String, onDismiss: () -> Unit) {
    val translation = koinInject<ArticleTranslation>()
    val youdao = koinInject<YoudaoDictionary>()
    val obsidianWriter = koinInject<ObsidianNoteWriter>()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(SelectionSheetState(source = text, isLoading = true)) }

    LaunchedEffect(text) {
        // The dictionary answers first: a single word or a short phrase comes from Youdao
        // and only what it does not know is handed to the AI endpoint.
        val entry = youdao.lookup(text).getOrNull()

        state = if (entry != null) {
            state.copy(dictionary = entry, isLoading = false)
        } else {
            val result = translation.translateNow(text)

            state.copy(
                translation = result.getOrNull(),
                error = result.exceptionOrNull()?.message,
                isLoading = false,
            )
        }
    }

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
                        buildClipVars(
                            SelectionClip(
                                text = state.source,
                                translation = clipTranslation(state),
                                dictionary = state.dictionary,
                            )
                        )
                    ).fold(
                        onSuccess = { R.string.translation_obsidian_saved },
                        onFailure = { R.string.translation_obsidian_error },
                    )
                }

                state = state.copy(obsidianMessageRes = messageRes)
            }
        },
        onDismiss = onDismiss,
    )
}

/**
 * A word the dictionary answered never reaches the translation endpoint, so the note
 * would quote nothing. Fall back to the first Chinese sense of the entry.
 */
private fun clipTranslation(state: SelectionSheetState): String {
    val translated = state.translation?.trim().orEmpty()

    return translated.ifEmpty { state.dictionary?.senses?.firstOrNull()?.trim().orEmpty() }
}
