package com.capyreader.app.translate

import com.capyreader.app.preferences.AppPreferences
import java.util.concurrent.ConcurrentHashMap

/**
 * Phrase-level entry point for translation. Keeps an in-memory cache so scrolling
 * back and forth over the same paragraph never costs another request.
 */
class TranslationService(
    private val appPreferences: AppPreferences,
    private val client: TranslationClient = TranslationClient(),
) {
    private val cache = ConcurrentHashMap<String, String>()

    val isConfigured: Boolean
        get() = settings().isConfigured

    fun settings(): TranslationSettings = with(appPreferences.translationOptions) {
        TranslationSettings(
            baseURL = baseURL.get(),
            apiKey = apiKey.get(),
            model = model.get(),
            prompt = prompt.get().ifBlank { TranslationDefaults.PROMPT },
        )
    }

    fun cachedModels(): List<String> {
        return appPreferences.translationOptions.cachedModels
            .get()
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    suspend fun refreshModels(): Result<List<String>> {
        val models = client.listModels(settings())

        models.onSuccess { ids ->
            appPreferences.translationOptions.cachedModels.set(ids.joinToString(separator = "\n"))
        }

        return models
    }

    fun cached(text: String): String? = cache[text]

    suspend fun translate(texts: List<String>): Result<Map<String, String>> {
        val settings = settings()

        if (!settings.isConfigured) {
            return Result.failure(TranslationError.NotConfigured)
        }

        val pending = texts
            .asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .filterNot { cache.containsKey(it) }
            .toList()

        var failure: Throwable? = null

        batches(pending).forEach { batch ->
            client.translate(settings, batch).fold(
                onSuccess = { translations ->
                    batch.forEachIndexed { index, text ->
                        translations.getOrNull(index)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { cache[text] = it }
                    }
                },
                onFailure = { failure = it },
            )
        }

        failure?.let { return Result.failure(it) }

        return Result.success(resolved(texts))
    }

    suspend fun translate(text: String): Result<String> {
        return translate(listOf(text)).mapCatching { translations ->
            translations[text] ?: throw TranslationError.InvalidResponse
        }
    }

    /**
     * Translates one selected phrase with the reader's own selection prompt. Not cached:
     * a selection is a one-off and the dictionary answers most single words anyway.
     */
    suspend fun translateSelection(text: String): Result<String> {
        val settings = settings().copy(
            prompt = appPreferences.translationOptions.selectionPrompt
                .get()
                .ifBlank { TranslationDefaults.SELECTION_PROMPT },
        )

        if (!settings.isConfigured) {
            return Result.failure(TranslationError.NotConfigured)
        }

        return client.translate(settings, listOf(text)).mapCatching { translations ->
            translations.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: throw TranslationError.InvalidResponse
        }
    }

    fun resolved(texts: Collection<String>): Map<String, String> {
        return texts.mapNotNull { text -> cache[text]?.let { text to it } }.toMap()
    }

    /**
     * Builds the Obsidian note body from the user's own prompt. Unlike [translate] this
     * is never cached: it depends on the passage pair, not on a single phrase.
     */
    suspend fun complete(prompt: String, source: String, translation: String): Result<String> {
        val settings = settings()

        if (!settings.isConfigured) {
            return Result.failure(TranslationError.NotConfigured)
        }

        return client.complete(
            settings = settings,
            systemPrompt = prompt,
            userContent = noteRequestContent(source = source, translation = translation),
        )
    }

    fun clearCache() {
        cache.clear()
    }

    private fun batches(texts: List<String>): List<List<String>> {
        val batches = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var characters = 0

        texts.forEach { text ->
            val exceedsCount = current.size >= MAX_BATCH_ITEMS
            val exceedsLength = characters + text.length > MAX_BATCH_CHARACTERS

            if (current.isNotEmpty() && (exceedsCount || exceedsLength)) {
                batches.add(current)
                current = mutableListOf()
                characters = 0
            }

            current.add(text)
            characters += text.length
        }

        if (current.isNotEmpty()) {
            batches.add(current)
        }

        return batches
    }

    companion object {
        private const val MAX_BATCH_ITEMS = 8
        private const val MAX_BATCH_CHARACTERS = 3_500
    }
}
