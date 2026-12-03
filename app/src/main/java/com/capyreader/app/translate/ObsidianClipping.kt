package com.capyreader.app.translate

import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * One clip: the selected passage, its translation, the dictionary entry that came back
 * and the page it was taken from. Everything the template can print is derived here.
 */
data class SelectionClip(
    val text: String,
    val translation: String,
    val dictionary: DictionaryEntry? = null,
    val pageTitle: String = "",
    val pageUrl: String = "",
    val youdaoLang: String = DEFAULT_YOUDAO_LANG,
) {
    companion object {
        const val DEFAULT_YOUDAO_LANG = "en"
    }
}

/**
 * The variables a note template can use, in the shape Gloss uses them, so a template
 * written for one tool renders the same in the other.
 */
internal fun buildClipVars(
    clip: SelectionClip,
    date: LocalDate = LocalDate.now(),
    time: LocalTime = LocalTime.now(),
): Map<String, String> {
    val source = clip.text.trim()
    val dictionary = clip.dictionary
    val dateText = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val timeText = time.format(DateTimeFormatter.ofPattern("HH:mm"))
    val youdaoURL = youdaoResultURL(clip.text, clip.youdaoLang)
    val host = runCatching { URI(clip.pageUrl).host }.getOrNull().orEmpty()

    val vars = buildMap {
        put("title", clip.text.oneLine(MAX_TITLE_LENGTH).ifBlank { clip.pageTitle.oneLine(MAX_TITLE_LENGTH) })
        put("source", source)
        put("translation", clip.translation)
        put("dict", dictionary?.toNoteMarkdown().orEmpty())
        put("desc", (dictionary?.summaryLine().orEmpty()).yamlString())
        put("phonetic", dictionary?.phoneticMarkdown().orEmpty())
        put("senses", dictionary?.sensesMarkdown().orEmpty())
        put("phrases", dictionary?.phrasesMarkdown().orEmpty())
        put("url", youdaoURL)
        put("youdao", youdaoURL)
        put("host", host)
        put("pageTitle", clip.pageTitle.oneLine(MAX_PAGE_TITLE_LENGTH))
        put("pageUrl", clip.pageUrl)
        put("slug", clip.text.safeFileName().ifBlank { dateText })
        put("date", dateText)
        put("time", timeText)
        put("datetime", "$dateText $timeText")
        put("lang", dictionary?.lang.orEmpty().ifBlank { detectLang(clip.text) })
    }

    // Older templates keep working: the previous names point at the same values.
    return vars + mapOf(
        "source_text" to vars.getValue("source"),
        "dictionary" to vars.getValue("dict"),
        "description" to vars.getValue("desc"),
        "note" to "",
    )
}

/** `https://www.youdao.com/result?word=hello&lang=en`, the page a reader can open. */
internal fun youdaoResultURL(word: String, lang: String = SelectionClip.DEFAULT_YOUDAO_LANG): String {
    val query = word.trim()

    if (query.isEmpty()) {
        return ""
    }

    val target = lang.trim().ifBlank { SelectionClip.DEFAULT_YOUDAO_LANG }

    return "$YOUDAO_RESULT_BASE?word=${query.urlEncoded()}&lang=${target.urlEncoded()}"
}

/** Caught by the template renderer; unknown `{{names}}` are left alone on purpose. */
private val PLACEHOLDER = Regex("\\{\\{\\s*([A-Za-z0-9_]+)\\s*\\}\\}")

internal fun renderNoteTemplate(template: String, vars: Map<String, String>): String =
    PLACEHOLDER.replace(template) { match ->
        val name = match.groupValues[1]
        vars[name] ?: match.value
    }

/** Text is flattened to one line and cut short so a variable never breaks the YAML. */
internal fun String.oneLine(max: Int = 120): String {
    val text = trim().replace(WHITESPACE_RUN, " ")

    return if (text.length > max) text.take((max - 1).coerceAtLeast(1)) + "…" else text
}

/** A double quoted YAML scalar: backslashes and quotes escaped, no line breaks. */
internal fun String.yamlString(): String {
    val text = trim().replace(WHITESPACE_RUN, " ").replace("\\", "\\\\").replace("\"", "\\\"")

    return "\"$text\""
}

/** File name safe on every file system Obsidian runs on. */
internal fun String.safeFileName(): String = replace(UNSAFE_FILE_CHARS, " ")
    .replace(WHITESPACE_RUN, " ")
    .trim('.', ' ')
    .take(80)
    .trim()

internal fun String.urlEncoded(): String = java.net.URLEncoder.encode(this, "UTF-8")

private fun detectLang(text: String): String = if (text.any { it.isHan() }) "zh" else "en"

private const val YOUDAO_RESULT_BASE = "https://www.youdao.com/result"
private const val MAX_TITLE_LENGTH = 120
private const val MAX_PAGE_TITLE_LENGTH = 200
private val WHITESPACE_RUN = Regex("\\s+")
private val UNSAFE_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
