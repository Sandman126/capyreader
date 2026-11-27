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
) {
    var enabled by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    val isConfigured: Boolean
        get() = service.isConfigured

    private val translations: SnapshotStateMap<String, String> = mutableStateMapOf()
    private val requested = mutableSetOf<String>()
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
            // Forget what was queued so switching back on asks for it again.
            requested.clear()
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

        val fresh = texts
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { !translations.containsKey(it) && requested.add(it) }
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

            while (pending.isNotEmpty()) {
                flush()
            }
        }
    }

    /** Translates one phrase on demand, used by the text selection sheet. */
    suspend fun translateNow(text: String): Result<String> {
        return service.translate(text).onFailure { error = it.message }
    }

    private suspend fun flush() {
        val batch = pending.toList()

        pending.clear()

        if (batch.isEmpty()) {
            return
        }

        service.translate(batch).fold(
            onSuccess = { translated -> translations.putAll(translated); error = null },
            onFailure = { failure ->
                error = failure.message
                batch.forEach(requested::remove)
            },
        )
    }

    companion object {
        private const val DEBOUNCE_MILLIS = 120L

        /** Phrases queued ahead of the request that is running; older ones are dropped. */
        private const val MAX_PENDING_PHRASES = 24

        /** Up to about a screen of paragraphs, kept small so a request returns quickly. */
        const val VISIBLE_PARAGRAPH_LIMIT = 12
    }
}
