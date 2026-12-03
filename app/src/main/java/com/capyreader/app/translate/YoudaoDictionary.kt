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
    val forms: List<DictionaryForm> = emptyList(),
    val synonyms: List<DictionarySynonym> = emptyList(),
    val webSenses: List<DictionaryWebSense> = emptyList(),
    val examples: List<DictionaryExample> = emptyList(),
    val authorityExamples: List<DictionaryExample> = emptyList(),
    val mediaExamples: List<DictionaryExample> = emptyList(),
    val lang: String = "",
) {
    /** What the side dock shows: phonetic, senses, phrases, nothing else. */
    fun toMarkdown(): String {
        val blocks = buildList {
            phonetic?.let { add(it) }

            if (senses.isNotEmpty()) {
                add(senses.joinToString(separator = "\n") { "- $it" })
            }

            if (phrases.isNotEmpty()) {
                add(phrasesMarkdown())
            }
        }

        return blocks.joinToString(separator = "\n\n")
    }

    /** The whole entry, section by section, the way a clipped note wants it. */
    fun toNoteMarkdown(): String {
        val blocks = buildList {
            phoneticMarkdown()?.let { add("**音标**\n$it") }

            if (senses.isNotEmpty()) {
                add("**释义**\n" + sensesMarkdown())
            }

            if (forms.isNotEmpty()) {
                add("**词形变化**\n" + forms.joinToString(separator = "\n") { "- ${it.name} ${it.value}" })
            }

            if (synonyms.isNotEmpty()) {
                add("**同近义词**\n" + synonyms.joinToString(separator = "\n") { "- ${it.markdown()}" })
            }

            if (phrases.isNotEmpty()) {
                add("**常用短语**\n" + phrasesMarkdown())
            }

            if (webSenses.isNotEmpty()) {
                add("**网络释义**\n" + webSensesMarkdown())
            }

            if (examples.isNotEmpty()) {
                add("**双语例句**\n" + examplesMarkdown(examples))
            }

            if (authorityExamples.isNotEmpty()) {
                add("**权威例句**\n" + examplesMarkdown(authorityExamples))
            }

            if (mediaExamples.isNotEmpty()) {
                add("**媒体例句**\n" + examplesMarkdown(mediaExamples))
            }
        }

        return blocks.joinToString(separator = "\n\n")
    }

    /** 音标 line only: `英 [..] 美 [..]`, or `拼音 ..` for a Chinese headword. */
    fun phoneticMarkdown(): String? = phonetic?.takeIf { it.isNotBlank() }

    fun sensesMarkdown(): String = senses.joinToString(separator = "\n") { "- $it" }

    fun phrasesMarkdown(): String = phrases.joinToString(separator = "\n") { phrase ->
        "- ${phrase.text}${phrase.translation.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()}".trim()
    }

    private fun webSensesMarkdown(): String = webSenses.joinToString(separator = "\n") { sense ->
        "- ${sense.value}${sense.support.takeIf { it > 0 }?.let { " $it" }.orEmpty()}"
    }

    private fun examplesMarkdown(items: List<DictionaryExample>): String =
        items.joinToString(separator = "\n") { example ->
            buildString {
                append("- ")
                append(example.text)
                example.translation?.takeIf { it.isNotBlank() }?.let { append(" —— $it") }
                example.source?.takeIf { it.isNotBlank() }?.let { append("（$it）") }
            }
        }

    /** One line for the frontmatter: phonetic plus every sense, spaces only. */
    fun summaryLine(): String = (listOfNotNull(phonetic) + senses).joinToString(separator = " ")
        .replace(WHITESPACE_RUN, " ")
        .trim()
}

data class DictionaryPhrase(
    val text: String,
    val translation: String,
)

data class DictionaryForm(
    val name: String,
    val value: String,
)

data class DictionarySynonym(
    val pos: String,
    val translation: String,
    val words: List<String>,
) {
    fun markdown(): String {
        val head = listOf(pos, translation).filter { it.isNotBlank() }.joinToString(separator = " ")
        return if (words.isEmpty()) head else "$head（${words.joinToString(separator = "、")}）"
    }
}

data class DictionaryWebSense(
    val value: String,
    val support: Int,
)

data class DictionaryExample(
    val text: String,
    val translation: String? = null,
    val source: String? = null,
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
private val WHITESPACE_RUN = Regex("\\s+")

/** Turns Youdao's verbose JSON into a [DictionaryEntry], or null when nothing was found. */
internal object YoudaoParser {
    private const val MAX_SENSE_LENGTH = 600
    private const val MAX_SHORT_LENGTH = 200
    private const val MAX_SENSE_ITEMS = 12
    private const val MAX_PHRASES = 8
    private const val MAX_FORMS = 10
    private const val MAX_SYNONYMS = 6
    private const val MAX_WEB_SENSES = 6
    private const val MAX_EXAMPLES = 5
    private const val MAX_AUTHORITY_EXAMPLES = 3
    private const val MAX_MEDIA_EXAMPLES = 3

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
        val forms = forms(ecWord)
        val synonyms = synonyms(root)
        val webSenses = webSenses(root)
        val examples = bilingualExamples(root)
        val authorityExamples = authorityExamples(root)
        val mediaExamples = mediaExamples(root)

        val everything = listOf(
            phonetic != null,
            senses.isNotEmpty(),
            phrases.isNotEmpty(),
            forms.isNotEmpty(),
            synonyms.isNotEmpty(),
            webSenses.isNotEmpty(),
            examples.isNotEmpty(),
            authorityExamples.isNotEmpty(),
            mediaExamples.isNotEmpty(),
        )

        if (everything.none { it }) {
            return null
        }

        return DictionaryEntry(
            query = query,
            phonetic = phonetic,
            audioURL = audioURL,
            senses = senses,
            phrases = phrases,
            forms = forms,
            synonyms = synonyms,
            webSenses = webSenses,
            examples = examples,
            authorityExamples = authorityExamples,
            mediaExamples = mediaExamples,
            lang = if (isChinese) "zh" else "en",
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
            .take(MAX_SENSE_ITEMS)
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

    private fun forms(word: JsonElement?): List<DictionaryForm> {
        val list = word?.field("wfs") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val form = item.element()?.field("wf") ?: return@mapNotNull null
                val name = form.field("name").text().take(40)
                val value = form.field("value").text().take(120)

                if (name.isEmpty() || value.isEmpty()) {
                    return@mapNotNull null
                }

                DictionaryForm(name = name, value = value)
            }
            .take(MAX_FORMS)
    }

    private fun synonyms(root: JsonObject): List<DictionarySynonym> {
        val list = root.field("syno")?.field("synos") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val syno = item.element()?.field("syno") ?: return@mapNotNull null
                val pos = syno.field("pos").text().take(40)
                val translation = syno.field("tran").text().take(MAX_SHORT_LENGTH)
                val words = (syno.field("ws") as? JsonArray).orEmpty()
                    .mapNotNull { entry -> entry.element()?.field("w").text().takeIf { it.isNotEmpty() } }
                    .take(6)

                if (translation.isEmpty() && words.isEmpty()) {
                    return@mapNotNull null
                }

                DictionarySynonym(pos = pos, translation = translation, words = words)
            }
            .take(MAX_SYNONYMS)
    }

    private fun webSenses(root: JsonObject): List<DictionaryWebSense> {
        val groups = root.field("web_trans")?.field("web-translation") as? JsonArray ?: return emptyList()
        val translations = groups.firstNotNullOfOrNull { it.element()?.field("trans") as? JsonArray }
            ?: return emptyList()

        return translations
            .mapNotNull { item ->
                val value = item.element()?.field("value").text().take(MAX_SHORT_LENGTH)

                if (value.isEmpty()) {
                    return@mapNotNull null
                }

                val support = item.element()?.field("support")?.text()?.toIntOrNull() ?: 0

                DictionaryWebSense(value = value, support = support)
            }
            .distinctBy { it.value }
            .take(MAX_WEB_SENSES)
    }

    private fun bilingualExamples(root: JsonObject): List<DictionaryExample> {
        val list = root.field("blng_sents_part")?.field("sentence-pair") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val element = item.element() ?: return@mapNotNull null
                val sentence = element.field("sentence").text().take(MAX_SENSE_LENGTH)
                val translation = element.field("sentence-translation").text().take(MAX_SENSE_LENGTH)

                if (sentence.isEmpty()) {
                    return@mapNotNull null
                }

                DictionaryExample(
                    text = sentence,
                    translation = translation.takeIf { it.isNotEmpty() },
                )
            }
            .take(MAX_EXAMPLES)
    }

    private fun authorityExamples(root: JsonObject): List<DictionaryExample> {
        val list = root.field("auth_sents_part")?.field("sent") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val element = item.element() ?: return@mapNotNull null
                val sentence = element.field("foreign").text().take(MAX_SENSE_LENGTH)

                if (sentence.isEmpty()) {
                    return@mapNotNull null
                }

                DictionaryExample(
                    text = sentence,
                    source = element.field("source").text().take(80).takeIf { it.isNotEmpty() },
                )
            }
            .take(MAX_AUTHORITY_EXAMPLES)
    }

    private fun mediaExamples(root: JsonObject): List<DictionaryExample> {
        val list = root.field("media_sents_part")?.field("sent") as? JsonArray ?: return emptyList()

        return list
            .mapNotNull { item ->
                val element = item.element() ?: return@mapNotNull null
                val sentence = element.field("eng").text().replace("<br>", " ").trim().take(MAX_SENSE_LENGTH)
                val translation = element.field("chn").text().replace("<br>", " ").trim().take(MAX_SENSE_LENGTH)

                if (sentence.isEmpty()) {
                    return@mapNotNull null
                }

                DictionaryExample(
                    text = sentence,
                    translation = translation.takeIf { it.isNotEmpty() },
                )
            }
            .take(MAX_MEDIA_EXAMPLES)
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
