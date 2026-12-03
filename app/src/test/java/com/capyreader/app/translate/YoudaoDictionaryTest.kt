package com.capyreader.app.translate

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoudaoDictionaryTest {
    private fun parse(query: String, payload: String) =
        YoudaoParser.parse(query, Json.parseToJsonElement(payload))

    @Test
    fun `reads the phonetics and senses of an english word`() {
        val entry = parse("much", ENGLISH_PAYLOAD)

        assertNotNull(entry)
        assertEquals("英 [ˈmʌtʃ] 美 [mʌtʃ]", entry?.phonetic)
        assertEquals(listOf("pron. 许多", "adv. 非常"), entry?.senses)
        assertTrue(entry?.audioURL.orEmpty().startsWith("https://dict.youdao.com/dictvoice?audio="))
    }

    @Test
    fun `keeps the phrases that come with an english word`() {
        val entry = parse("much", ENGLISH_PAYLOAD)

        assertEquals(1, entry?.phrases?.size)
        assertEquals("much as", entry?.phrases?.first()?.text)
        assertEquals("尽管", entry?.phrases?.first()?.translation)
    }

    @Test
    fun `reads a chinese headword with its pinyin`() {
        val entry = parse("许多", CHINESE_PAYLOAD)

        assertNotNull(entry)
        assertEquals("拼音 xǔ duō", entry?.phonetic)
        assertEquals(listOf("许多"), entry?.senses)
        assertTrue(entry?.audioURL.orEmpty().contains("type=2"))
    }

    @Test
    fun `has no entry when the dictionary knows nothing`() {
        assertNull(parse("asdfgh", """{"ec":{"word":[]}}"""))
        assertNull(parse("asdfgh", "{}"))
    }

    @Test
    fun `renders the entry as markdown for a note`() {
        val markdown = parse("much", ENGLISH_PAYLOAD)?.toMarkdown().orEmpty()

        assertTrue(markdown.contains("英 [ˈmʌtʃ]"))
        assertTrue(markdown.contains("- pron. 许多"))
        assertTrue(markdown.contains("- much as 尽管"))
    }

    @Test
    fun `only looks up words and short phrases`() {
        assertTrue(isDictionaryQuery("much"))
        assertTrue(isDictionaryQuery("look up"))
        assertTrue(isDictionaryQuery("许多"))

        assertFalse(isDictionaryQuery(""))
        assertFalse(isDictionaryQuery("   "))
        assertFalse(isDictionaryQuery("this is a whole sentence"))
        assertFalse(isDictionaryQuery("。"))
        assertFalse(isDictionaryQuery("许多许多许多许多许多"))
    }

    private companion object {
        const val ENGLISH_PAYLOAD = """
            {"ec":{"word":[{"ukphone":"ˈmʌtʃ","usphone":"mʌtʃ","usspeech":"much&type=2",
            "trs":[{"tr":[{"l":{"i":["pron. 许多"]}}]},{"tr":[{"l":{"i":["adv. 非常"]}}]}]}]},
            "phrs":{"phrs":[{"phr":{"headword":{"l":{"i":"much as"}},
            "trs":[{"tr":[{"l":{"i":"尽管"}}]}]}}]}}
        """

        const val CHINESE_PAYLOAD = """
            {"ce":{"word":[{"trs":[{"tr":[{"l":{"#tran":"许多"}}]}]}]},
            "simple":{"word":[{"phone":"xǔ duō"}]}}
        """
    }
}
