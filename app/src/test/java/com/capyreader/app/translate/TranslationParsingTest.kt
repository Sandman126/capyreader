package com.capyreader.app.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslationParsingTest {
    @Test
    fun `reads the assistant message from a chat completion`() {
        val payload = """
            {"choices":[{"message":{"role":"assistant","content":"  你好  "}}]}
        """.trimIndent()

        assertEquals("你好", parseChatContent(payload))
    }

    @Test
    fun `sorts and de-duplicates model ids`() {
        val payload = """
            {"data":[{"id":"b-model"},{"id":"a-model"},{"id":"a-model"}]}
        """.trimIndent()

        assertEquals(listOf("a-model", "b-model"), parseModels(payload))
    }

    @Test
    fun `reads a json array wrapped in prose and code fences`() {
        val content = """
            Here you go:
            ```json
            ["你好", "世界"]
            ```
        """.trimIndent()

        assertEquals(listOf("你好", "世界"), parseTranslations(content, expectedCount = 2))
    }

    @Test
    fun `rejects an array with the wrong number of entries`() {
        assertNull(parseTranslations("""["only one"]""", expectedCount = 2))
    }

    @Test
    fun `falls back to the whole message for a single segment`() {
        assertEquals(
            listOf("你好"),
            parseTranslations("```\n你好\n```", expectedCount = 1),
        )
    }

    @Test
    fun `asks for a json array of the same length`() {
        val content = translationRequestContent(listOf("hello", "world"))

        assertEquals(true, content.contains("""["hello","world"]"""))
        assertEquals(true, content.contains("2 段"))
    }
}
