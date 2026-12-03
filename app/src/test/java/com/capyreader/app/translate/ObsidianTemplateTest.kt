package com.capyreader.app.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ObsidianTemplateTest {
    private val date = LocalDate.of(2026, 12, 3)
    private val time = LocalTime.of(11, 30)

    private val dictionary = DictionaryEntry(
        query = "hello",
        phonetic = "英 [həˈləʊ] 美 [həˈloʊ]",
        audioURL = null,
        senses = listOf("int. 喂，你好", "n. 招呼，问候"),
        phrases = listOf(DictionaryPhrase(text = "say hello", translation = "打招呼")),
        forms = listOf(DictionaryForm(name = "复数", value = "hellos")),
        synonyms = listOf(
            DictionarySynonym(pos = "int.", translation = "喂；哈罗", words = listOf("hallo", "holloo")),
        ),
        webSenses = listOf(DictionaryWebSense(value = "您好", support = 1466)),
        examples = listOf(
            DictionaryExample(text = "\"Hello, Paul,\" they chorused.", translation = "“你好，保罗。”他们齐声问候道。"),
        ),
        authorityExamples = listOf(
            DictionaryExample(text = "I also want to say a special hello to Diane.", source = "WHITEHOUSE"),
        ),
        mediaExamples = listOf(
            DictionaryExample(text = "Hello, good looking!", translation = "你好，帅哥！"),
        ),
        lang = "en",
    )

    private fun vars(dictionary: DictionaryEntry? = this.dictionary) = buildClipVars(
        SelectionClip(
            text = "hello",
            translation = "你好",
            dictionary = dictionary,
            pageTitle = "A short history of greetings",
            pageUrl = "https://example.com/posts/hello",
        ),
        date = date,
        time = time,
    )

    @Test
    fun `renders the default template without leaving a placeholder behind`() {
        val note = renderNoteTemplate(TranslationDefaults.TEMPLATE, vars())

        assertFalse(note.contains("{{"))
        assertTrue(note.contains("title: \"hello\""))
        assertTrue(note.contains("source: https://www.youdao.com/result?word=hello&lang=en"))
        assertTrue(note.contains("clipped: 2026-12-03 11:30"))
        assertTrue(note.contains("  - clipping"))
        assertTrue(note.contains("## hello"))
        assertTrue(note.contains("> 你好"))
        assertTrue(note.contains("**音标**"))
    }

    @Test
    fun `description is one quoted yaml line with phonetic and senses`() {
        val note = renderNoteTemplate("description: {{desc}}", vars())

        assertEquals(
            "description: \"英 [həˈləʊ] 美 [həˈloʊ] int. 喂，你好 n. 招呼，问候\"",
            note,
        )
    }

    @Test
    fun `dictionary block keeps every section youdao answers with`() {
        val dict = vars().getValue("dict")

        listOf(
            "**音标**\n英 [həˈləʊ] 美 [həˈloʊ]",
            "**释义**\n- int. 喂，你好\n- n. 招呼，问候",
            "**词形变化**\n- 复数 hellos",
            "**同近义词**\n- int. 喂；哈罗（hallo、holloo）",
            "**常用短语**\n- say hello 打招呼",
            "**网络释义**\n- 您好 1466",
            "**双语例句**\n- \"Hello, Paul,\" they chorused. —— “你好，保罗。”他们齐声问候道。",
            "**权威例句**\n- I also want to say a special hello to Diane.（WHITEHOUSE）",
            "**媒体例句**\n- Hello, good looking! —— 你好，帅哥！",
        ).forEach { section -> assertTrue("missing $section", dict.contains(section)) }
    }

    @Test
    fun `page variables come from the article, the dictionary ones from the entry`() {
        val rendered = renderNoteTemplate(
            "{{source}}|{{translation}}|{{host}}|{{pageTitle}}|{{pageUrl}}|{{slug}}|{{lang}}|" +
                "{{phonetic}}|{{senses}}|{{phrases}}|{{url}}|{{youdao}}|{{date}}|{{time}}|{{datetime}}",
            vars(),
        )

        assertEquals(
            "hello|你好|example.com|A short history of greetings|https://example.com/posts/hello|hello|en|" +
                "英 [həˈləʊ] 美 [həˈloʊ]|- int. 喂，你好\n- n. 招呼，问候|- say hello 打招呼|" +
                "https://www.youdao.com/result?word=hello&lang=en|" +
                "https://www.youdao.com/result?word=hello&lang=en|2026-12-03|11:30|2026-12-03 11:30",
            rendered,
        )
    }

    @Test
    fun `a clip without a dictionary entry still renders`() {
        val rendered = vars(dictionary = null)

        assertEquals("", rendered.getValue("dict"))
        assertEquals("\"\"", rendered.getValue("desc"))
        assertEquals("en", rendered.getValue("lang"))
        assertTrue(renderNoteTemplate(TranslationDefaults.TEMPLATE, rendered).contains("> 你好"))
    }

    @Test
    fun `long selections are cut in the title but kept whole in the source`() {
        val long = "a".repeat(200)
        val rendered = buildClipVars(
            SelectionClip(text = long, translation = "翻译"),
            date = date,
            time = time,
        )

        assertEquals(120, rendered.getValue("title").length)
        assertEquals(200, rendered.getValue("source").length)
        assertTrue(rendered.getValue("title").endsWith("…"))
    }

    @Test
    fun `unknown placeholders are left untouched`() {
        assertEquals("{{made_up}} hello", renderNoteTemplate("{{made_up}} {{title}}", vars()))
    }

    @Test
    fun `quotes and backslashes are escaped inside the description`() {
        val entry = DictionaryEntry(
            query = "say \"hi\"",
            phonetic = null,
            audioURL = null,
            senses = listOf("v. say \"hi\" \\ bye"),
            phrases = emptyList(),
        )

        val rendered = renderNoteTemplate("{{desc}}", buildClipVars(
            SelectionClip(text = "say \"hi\"", translation = "问好", dictionary = entry),
            date = date,
            time = time,
        ))

        assertEquals("\"v. say \\\"hi\\\" \\\\ bye\"", rendered)
    }
}
