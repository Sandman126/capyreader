package com.capyreader.app.translate

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** One headword the dictionary knows, trimmed down to what a reader needs on screen. */
data class DictionaryEntry(
    val query: String,
    val phonetic: String?,
    val audioURL: String?,
    val senses: List<String>,
    val phrases: List<DictionaryPhrase>,
) {
    fun toMarkdown(): String {
        val blocks = buildList {
            phonetic?.let { add(it) }

            if (senses.isNotEmpty()) {
                add(senses.joinToString(separator = "\n") { "- $it" })
            }

            if (phrases.isNotEmpty()) {
                add(
                    phrases.joinToString(separator = "\n") { phrase ->
                        "- ${phrase.text}${phrase.translation.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()}"
                    }
                )
            }
        }

        return blocks.joinToString(separator = "\n\n")
    }
}

data class DictionaryPhrase(
    val text: String,
    val translation: String,
)

/**
 * Looks a word up in Youdao's free dictionary endpoint, the same one the side dock's
 * translation bubble uses: `https://dict.youdao.com/jsonapi?q=<word>`. No key, no account,
 * and it only answers for words and short phrases.
 */
class YoudaoDictionary(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    /**
     * Returns success with null when the text is not worth looking up or the dictionary
     * has no entry for it; only network and protocol problems come back as failures.
     */
    suspend fun lookup(text: String): Result<DictionaryEntry?> {
        val query = text.trim()

        if (!isDictionaryQuery(query)) {
            return Result.success(null)
        }

        var error: Throwable? = null

        repeat(ATTEMPTS) { attempt ->
            try {
                val entry = requestOnce(query)

                if (entry != null) {
                    return Result.success(entry)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                error = e
            } catch (e: TranslationError) {
                error = e
            } catch (e: Throwable) {
                error = TranslationError.InvalidResponse
            }

            if (attempt < ATTEMPTS - 1) {
                delay(RETRY_DELAY_MILLIS * (attempt + 1))
            }
        }

        return error?.let(Result.Companion::failure) ?: Result.success(null)
    }

    private suspend fun requestOnce(query: String): DictionaryEntry? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(dictURL(query))
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw TranslationError.Http(code = response.code, detail = response.body.string())
            }

            val payload = response.body.string()

            YoudaoParser.parse(query, Json.parseToJsonElement(payload))
        }
    }

    companion object {
        private const val DICT_API = "https://dict.youdao.com/jsonapi"
        private const val ATTEMPTS = 3
        private const val RETRY_DELAY_MILLIS = 600L
        private const val USER_AGENT = "CapyReader"

        internal fun dictURL(query: String): String =
            "$DICT_API?q=${URLEncoder.encode(query, "UTF-8")}"

        internal fun voiceURL(speech: String): String =
            "https://dict.youdao.com/dictvoice?audio=$speech"

        internal fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Whether a selection is a word or a short phrase worth a dictionary lookup. Mirrors the
 * rule the side dock uses: at most 30 characters, at most three words, and eight
 * characters at most when the text is Chinese.
 */
internal fun isDictionaryQuery(text: String): Boolean {
    val value = text.trim()

    if (value.isEmpty() || value.length > 30) {
        return false
    }

    if (value.any { it.isWhitespace() } && value.split(WHITESPACE).count { it.isNotEmpty() } > 3) {
        return false
    }

    if (value.any { it.isHan() }) {
        return value.length <= 8
    }

    return value.any { it.isLetter() }
}

private val WHITESPACE = Regex("\\s+")

/** Turns Youdao's verbose JSON into a [DictionaryEntry], or null when nothing was found. */
internal object YoudaoParser {
    private const val MAX_SENSE_LENGTH = 600
    private const val MAX_SHORT_LENGTH = 200
    private const val MAX_SENSES = 12
    private const val MAX_PHRASES = 8

    fun parse(query: String, payload: JsonElement): DictionaryEntry? {
        val root = payload as? JsonObject ?: return null
        val ecWord = root.field("ec")?.field("word")?.element()
        val ceWord = root.field("ce")?.field("word")?.element()
        val simpleWord = root.field("simple")?.field("word")?.element()
        val isChinese = query.any { it.isHan() }

        val phonetic = when {
            ecWord != null -> englishPhonetic(ecWord)
            else -> simpleWord?.field("phone")?.text()?.takeIf { it.isNotEmpty() }?.let { "拼音 $it" }
        }

        val audioURL = when {
            ecWord != null -> englishVoiceURL(ecWord)
            isChinese || ceWord != null -> chineseVoiceURL(query)
            else -> null
        }

        val senses = if (ecWord != null) englishSenses(ecWord) else chineseSenses(ceWord)
        val phrases = phrases(root)

        if (phonetic == null && senses.isEmpty() && phrases.isEmpty()) {
            return null
        }

        return DictionaryEntry(
            query = query,
            phonetic = phonetic,
            audioURL = audioURL,
            senses = senses,
            phrases = phrases,
        )
    }

    private fun englishPhonetic(word: JsonElement): String? {
        val uk = word.field("ukphone").text()
        val us = word.field("usphone").text()
        val parts = buildList {
            if (uk.isNotEmpty()) add("英 [$uk]")
            if (us.isNotEmpty()) add("美 [$us]")
        }

        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = " ")
    }

    private fun englishVoiceURL(word: JsonElement): String? {
        val speech = word.field("usspeech").text().ifEmpty { word.field("ukspeech").text() }

        return speech.takeIf { it.isNotEmpty() }?.let(YoudaoDictionary::voiceURL)
    }

    private fun chineseVoiceURL(query: String): String =
        YoudaoDictionary.voiceURL("${URLEncoder.encode(query, "UTF-8")}&type=2")

    private fun englishSenses(word: JsonElement): List<String> =
        sensesOf(word, key = "i")

    private fun chineseSenses(word: JsonElement?): List<String> =
        word?.let { sensesOf(it, key = "#tran") }.orEmpty()

    private fun sensesOf(word: JsonElement, key: String): List<String> {
        val translations = word.field("trs") as? JsonArray ?: return emptyList()

        return translations
            .mapNotNull { item -> item.element()?.field("tr")?.element()?.field("l")?.field(key)?.text() }
            .map { it.take(MAX_SENSE_LENGTH) }
            .filter { it.isNotEmpty() }
            .take(MAX_SENSES)
    }

    private fun phrases(root: JsonObject): List<DictionaryPhrase> {
        val list = root.field("phrs")?.field("phrs") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val phrase = item.element()?.field("phr") ?: return@mapNotNull null
                val head = phrase.field("headword")?.field("l")?.field("i").text().take(MAX_SHORT_LENGTH)
                val translation = phrase.field("trs")
                    ?.element()
                    ?.field("tr")
                    ?.element()
                    ?.field("l")
                    ?.field("i")
                    .text()
                    .take(MAX_SHORT_LENGTH)

                if (head.isEmpty() && translation.isEmpty()) {
                    return@mapNotNull null
                }

                DictionaryPhrase(text = head, translation = translation)
            }
            .take(MAX_PHRASES)
    }
}

/** Youdao wraps most values in a one element array. */
private fun JsonElement?.element(): JsonElement? = when (this) {
    null, is JsonNull -> null
    is JsonArray -> firstOrNull { it !is JsonNull }
    else -> this
}

private fun JsonElement?.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)

/** Raw string of a JSON value, with any markup the dictionary adds stripped out. */
internal fun JsonElement?.text(): String {
    val primitive = element() as? JsonPrimitive ?: return ""

    return primitive.content
        .replace(TAG, "")
        .replace(WHITESPACE_LITERAL, " ")
        .trim()
}

private val TAG = Regex("<[^>]*>")
private val WHITESPACE_LITERAL = Regex("\\s+")
