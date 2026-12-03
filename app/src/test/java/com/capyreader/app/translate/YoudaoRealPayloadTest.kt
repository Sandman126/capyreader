package com.capyreader.app.translate

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Runs the parser and the note renderer over a real `dict.youdao.com/jsonapi` answer, so
 * the section labels and the template are checked against what the endpoint actually sends.
 */
class YoudaoRealPayloadTest {
    private val payload: String by lazy {
        checkNotNull(javaClass.classLoader?.getResourceAsStream("youdao-hello.json")) {
            "missing test resource youdao-hello.json"
        }.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    @Test
    fun `reads every section out of a real answer`() {
        val entry = YoudaoParser.parse("hello", Json.parseToJsonElement(payload))

        checkNotNull(entry)
        assertEquals("英 [həˈləʊ] 美 [həˈloʊ]", entry.phonetic)
        assertTrue(entry.senses.isNotEmpty())
        assertTrue(entry.phrases.isNotEmpty())
        assertTrue(entry.forms.isNotEmpty())
        assertTrue(entry.synonyms.isNotEmpty())
        assertTrue(entry.webSenses.isNotEmpty())
        assertTrue(entry.examples.isNotEmpty())
    }

    @Test
    fun `renders a whole note from the real answer`() {
        val entry = checkNotNull(YoudaoParser.parse("hello", Json.parseToJsonElement(payload)))
        val vars = buildClipVars(
            SelectionClip(
                text = "hello",
                translation = "你好",
                dictionary = entry,
                pageTitle = "Greetings",
                pageUrl = "https://example.com/hello",
            ),
            date = LocalDate.of(2026, 12, 3),
            time = LocalTime.of(18, 30),
        )

        val note = renderNoteTemplate(TranslationDefaults.TEMPLATE, vars)

        assertFalse(note.contains("{{"))
        assertTrue(note.startsWith("---\ntitle: \"hello\""))
        assertTrue(note.contains("source: https://www.youdao.com/result?word=hello&lang=en"))
        assertTrue(note.contains("clipped: 2026-12-03 18:30"))
        assertTrue(note.contains("**音标**"))
        assertTrue(note.contains("**释义**"))
        assertTrue(note.contains("**词形变化**"))
        assertTrue(note.contains("**同近义词**"))
        assertTrue(note.contains("**常用短语**"))
        assertTrue(note.contains("**网络释义**"))
        assertTrue(note.contains("**双语例句**"))
        assertTrue(note.contains("> 你好"))
        // Frontmatter stays a valid handful of lines: no newline leaked in from a variable.
        val frontmatter = note.substringAfter("---\n").substringBefore("\n---")
        assertTrue(frontmatter.lines().size <= 8)
    }
}
