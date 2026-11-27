package com.capyreader.app.translate

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ObsidianTemplateTest {
    @Test
    fun `substitutes every placeholder of the default template`() {
        val entry = ObsidianEntry(
            title = "标题",
            author = "作者",
            url = "https://example.com/article",
            feed = "订阅源",
            sourceText = "Hello world",
            translation = "你好，世界",
        )

        val note = renderNoteTemplate(
            template = TranslationDefaults.TEMPLATE,
            entry = entry,
            date = LocalDate.of(2026, 11, 27),
            time = LocalTime.of(9, 5),
        )

        assertEquals(true, note.contains("标题"))
        assertEquals(true, note.contains("你好，世界"))
        assertEquals(true, note.contains("> Hello world"))
        assertEquals(true, note.contains("https://example.com/article"))
        assertEquals(true, note.contains("2026-11-27"))
        assertEquals(true, note.contains("09:05"))
        assertEquals(false, note.contains("{{"))
    }
}
