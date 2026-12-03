package com.capyreader.app.translate

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * App-wide translation toggle plus the translations gathered for what is on screen.
 *
 * Translation follows the viewport: every layout pass reports the phrases that are
 * currently visible and only those get sent, batched behind a short debounce so a
 * scroll does not fire a request per pixel.
 */
@Stable
class ArticleTranslation(
    private val service: TranslationService,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val now: () -> Long = System::currentTimeMillis,
) {
    var enabled by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    /** True while a translation request is on its way, so the reader can show a spinner. */
    var isTranslating by mutableStateOf(false)
        private set

    val isConfigured: Boolean
        get() = service.isConfigured

    private val translations: SnapshotStateMap<String, String> = mutableStateMapOf()

    /** Phrases queued or in flight right now; cleared once their request comes back. */
    private val requested = mutableSetOf<String>()

    /** Phrases that failed, with the time before which they must not be asked again. */
    private val retryAt = mutableMapOf<String, Long>()

    private val pending = linkedSetOf<String>()
    private var flushJob: Job? = null

    fun toggle() {
        updateEnabled(!enabled)
    }

    /** Also used to switch translation off when the master setting is turned off. */
    fun updateEnabled(value: Boolean) {
        if (enabled == value) {
            return
        }

        enabled = value

        if (!enabled) {
            error = null
            pending.clear()
            requested.clear()
            retryAt.clear()
            flushJob?.cancel()
        }
    }

    /**
     * The translation for [text], or null while it is still on its way (or when
     * translation is switched off).
     */
    fun translation(text: String): String? {
        if (!enabled) {
            return null
        }

        val key = text.trim()

        if (key.isEmpty()) {
            return null
        }

        return translations[key]
    }

    /** Reports the phrases on screen. Safe to call on every layout pass. */
    fun reportVisible(texts: Collection<String>) {
        if (!enabled) {
            return
        }

        val at = now()

        val fresh = texts
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { !translations.containsKey(it) }
            // Anything already in Chinese is left alone: the endpoint would translate it
            // into the language it is written in.
            .filter { !it.containsChinese() }
            // A phrase that failed is asked again the next time it shows up, once its
            // cooldown has passed.
            .filter { at >= (retryAt[it] ?: 0L) }
            .filter { requested.add(it) }
            .toList()

        if (fresh.isEmpty()) {
            return
        }

        pending.addAll(fresh)

        // A fast fling reports far more rows than a request can keep up with. Keep the
        // newest ones: the older phrases are already off screen, and dropping them (and
        // their "asked" mark) means coming back to them asks again.
        while (pending.size > MAX_PENDING_PHRASES) {
            val oldest = pending.first()

            pending.remove(oldest)
            requested.remove(oldest)
        }

        // A single drain job per burst: the debounce only delays the first request, and
        // anything reported while that request is in flight is sent right after it, so a
        // fast scroll fills in as it goes instead of waiting for the scroll to stop.
        if (flushJob?.isActive == true) {
            return
        }

        flushJob = scope.launch {
            delay(DEBOUNCE_MILLIS)

            isTranslating = true

            try {
                while (pending.isNotEmpty()) {
                    flush()
                }
            } finally {
                isTranslating = false
            }
        }
    }

    /**
     * Forgets the phrases that are queued but not sent yet.
     *
     * The article list calls this when a fling starts: rows that flew past are not
     * worth a request, and dropping their marks means they are asked for again if the
     * reader scrolls back to them.
     */
    fun discardQueued() {
        requested.removeAll(pending)
        pending.clear()
    }

    /** Translates one phrase on demand, used by the text selection sheet. */
    suspend fun translateNow(text: String): Result<String> {
        return service.translateSelection(text).onFailure { error = it.message }
    }

    private suspend fun flush() {
        val batch = pending.toList()

        pending.clear()

        if (batch.isEmpty()) {
            return
        }

        val at = now()

        // A request that never comes back would leave its phrases marked as asked for
        // good, so give it a ceiling and treat the timeout as a failure.
        val result = withTimeoutOrNull(REQUEST_TIMEOUT_MILLIS) { service.translate(batch) }
            ?: Result.failure(TranslationError.InvalidResponse)

        result.fold(
            onSuccess = { translated ->
                translations.putAll(translated)
                error = null

                batch.forEach {
                    requested.remove(it)
                    retryAt.remove(it)
                }
            },
            onFailure = { failure ->
                error = failure.message

                // Whatever ended up untranslated is asked again the next time it is
                // reported, so scrolling back fills it in.
                batch.forEach {
                    requested.remove(it)
                    retryAt[it] = at + RETRY_COOLDOWN_MILLIS
                }
            },
        )
    }

    companion object {
        private const val DEBOUNCE_MILLIS = 120L

        /** How long a phrase that failed waits before it is asked for again. */
        private const val RETRY_COOLDOWN_MILLIS = 5_000L

        /** Ceiling for one request, so a hang cannot hide the phrases it carried. */
        private const val REQUEST_TIMEOUT_MILLIS = 90_000L

        /** Phrases queued ahead of the request that is running; older ones are dropped. */
        private const val MAX_PENDING_PHRASES = 24

        /** Up to about a screen of paragraphs, kept small so a request returns quickly. */
        const val VISIBLE_PARAGRAPH_LIMIT = 12
    }
}
