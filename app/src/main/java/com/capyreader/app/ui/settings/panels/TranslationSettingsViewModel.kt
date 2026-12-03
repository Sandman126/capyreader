package com.capyreader.app.ui.settings.panels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translate.TranslationService
import kotlinx.coroutines.launch

class TranslationSettingsViewModel(
    private val appPreferences: AppPreferences,
    private val translationService: TranslationService,
) : ViewModel() {
    var enabled by mutableStateOf(options.enabled.get())
        private set

    var endpoint by mutableStateOf(options.baseURL.get())
        private set

    var apiKey by mutableStateOf(options.apiKey.get())
        private set

    var model by mutableStateOf(options.model.get())
        private set

    var prompt by mutableStateOf(options.prompt.get())
        private set

    var selectionPrompt by mutableStateOf(options.selectionPrompt.get())
        private set

    var obsidianFolder by mutableStateOf(options.obsidianFolder.get())
        private set

    var notePath by mutableStateOf(options.obsidianNotePath.get())
        private set

    var obsidianPrompt by mutableStateOf(options.obsidianPrompt.get())
        private set

    var template by mutableStateOf(options.obsidianTemplate.get())
        private set

    var models by mutableStateOf(translationService.cachedModels())
        private set

    var isRefreshingModels by mutableStateOf(false)
        private set

    var modelsError by mutableStateOf<String?>(null)
        private set

    fun updateEnabled(value: Boolean) {
        enabled = value

        options.enabled.set(value)
    }

    fun updateEndpoint(value: String) {
        endpoint = value

        options.baseURL.set(value)

        invalidateModels()
    }

    fun updateApiKey(value: String) {
        apiKey = value

        options.apiKey.set(value)

        invalidateModels()
    }

    fun updateModel(value: String) {
        model = value

        options.model.set(value)

        translationService.clearCache()
    }

    fun updatePrompt(value: String) {
        prompt = value

        options.prompt.set(value)

        translationService.clearCache()
    }

    fun updateObsidianFolder(value: String) {
        obsidianFolder = value

        options.obsidianFolder.set(value)
    }

    fun updateNotePath(value: String) {
        notePath = value

        options.obsidianNotePath.set(value)
    }

    fun updateSelectionPrompt(value: String) {
        selectionPrompt = value

        options.selectionPrompt.set(value)
    }

    fun updateObsidianPrompt(value: String) {
        obsidianPrompt = value

        options.obsidianPrompt.set(value)
    }

    fun updateTemplate(value: String) {
        template = value

        options.obsidianTemplate.set(value)
    }

    fun refreshModels() {
        if (isRefreshingModels) {
            return
        }

        isRefreshingModels = true
        modelsError = null

        viewModelScope.launch {
            translationService.refreshModels().fold(
                onSuccess = { ids -> models = ids },
                onFailure = { error -> modelsError = error.message.orEmpty() },
            )

            isRefreshingModels = false
        }
    }

    private fun invalidateModels() {
        models = emptyList()
        modelsError = null
        options.cachedModels.set("")
    }

    private val options: AppPreferences.TranslationOptions
        get() = appPreferences.translationOptions
}
