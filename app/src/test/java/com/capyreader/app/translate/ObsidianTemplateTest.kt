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
            note = "- 要点一\n- 要点二",
        )

        val note = renderNoteTemplate(
            template = TranslationDefaults.TEMPLATE,
            entry = entry,
            date = LocalDate.of(2026, 11, 27),
            time = LocalTime.of(9, 5),
        )

        assertEquals(true, note.contains("标题"))
        assertEquals(true, note.contains("- 要点一"))
        assertEquals(true, note.contains("> Hello world"))
        assertEquals(true, note.contains("https://example.com/article"))
        assertEquals(true, note.contains("2026-11-27"))
        assertEquals(true, note.contains("09:05"))
        assertEquals(false, note.contains("{{"))
    }

    @Test
    fun `keeps the translation placeholder available for hand written templates`() {
        val entry = ObsidianEntry(translation = "你好，世界", note = "- 要点")

        val note = renderNoteTemplate(
            template = "{{note}}\n\n## 译文\n\n{{translation}}",
            entry = entry,
        )

        assertEquals("- 要点\n\n## 译文\n\n你好，世界", note)
    }

    @Test
    fun `fills the clipper variables the same way the gloss notes do`() {
        val entry = ObsidianEntry(
            title = "Much Ado About Nothing",
            author = "Shakespeare",
            url = "https://example.com/much",
            feed = "Books",
            sourceText = "much",
            translation = "许多",
            phonetic = "英 [mʌtʃ] 美 [mʌtʃ]",
            senses = "- pron. 许多",
            phrases = "- much as 尽管",
            description = "英 [mʌtʃ] 美 [mʌtʃ] - pron. 许多",
        )

        val note = renderNoteTemplate(
            template = "{{source}}|{{host}}|{{pageTitle}}|{{slug}}|{{description}}|{{phonetic}}|" +
                "{{senses}}|{{phrases}}|{{datetime}}|{{source_text}}",
            entry = entry,
            date = LocalDate.of(2026, 12, 3),
            time = LocalTime.of(11, 30),
        )

        assertEquals(
            "https://example.com/much|example.com|Much Ado About Nothing|much-ado-about-nothing|" +
                "英 [mʌtʃ] 美 [mʌtʃ] - pron. 许多|英 [mʌtʃ] 美 [mʌtʃ]|- pron. 许多|- much as 尽管|" +
                "2026-12-03 11:30|much",
            note,
        )
    }

    @Test
    fun `leaves the description empty when there is no dictionary entry`() {
        val entry = ObsidianEntry(sourceText = "much", translation = "许多")

        val note = renderNoteTemplate("{{description}}", entry = entry)

        assertEquals("许多", note)
    }
}
