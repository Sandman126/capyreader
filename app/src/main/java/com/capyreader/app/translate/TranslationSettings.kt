package com.capyreader.app.translate

data class TranslationSettings(
    val baseURL: String,
    val apiKey: String,
    val model: String,
    val prompt: String,
) {
    val isConfigured: Boolean
        get() = baseURL.isNotBlank() && model.isNotBlank()

    val chatURL: String
        get() = endpoint(CHAT_PATH)

    val modelsURL: String
        get() = endpoint(MODELS_PATH)

    internal fun endpoint(path: String): String {
        val trimmed = baseURL.trim().trimEnd('/')

        if (trimmed.isEmpty()) {
            return ""
        }

        if (trimmed.endsWith("/$path")) {
            return trimmed
        }

        // Accept a full chat completions URL so a pasted endpoint just works.
        if (path == CHAT_PATH && trimmed.endsWith("/chat/completions")) {
            return trimmed
        }

        return "$trimmed/$path"
    }

    companion object {
        private const val CHAT_PATH = "chat/completions"
        private const val MODELS_PATH = "models"
    }
}
