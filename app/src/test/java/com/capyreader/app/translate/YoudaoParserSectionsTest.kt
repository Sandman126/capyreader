package com.capyreader.app.translate

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoudaoParserSectionsTest {
    private fun parse(query: String, payload: String) =
        YoudaoParser.parse(query, Json.parseToJsonElement(payload))

    @Test
    fun `reads forms, synonyms, web senses and examples`() {
        val entry = parse("hello", PAYLOAD)!!

        assertEquals("英 [həˈləʊ] 美 [həˈloʊ]", entry.phonetic)
        assertEquals(listOf("int. 喂，你好", "n. 招呼，问候"), entry.senses)
        assertEquals(listOf("say hello"), entry.phrases.map { it.text })
        assertEquals(listOf("打招呼"), entry.phrases.map { it.translation })
        assertEquals(listOf(DictionaryForm(name = "复数", value = "hellos")), entry.forms)
        assertEquals(
            listOf(DictionarySynonym(pos = "int.", translation = "喂；哈罗", words = listOf("hallo", "holloo"))),
            entry.synonyms,
        )
        assertEquals(listOf(DictionaryWebSense(value = "您好", support = 1466)), entry.webSenses)
        assertEquals(
            listOf(DictionaryExample(text = "\"Hello, Paul,\" they chorused.", translation = "“你好，保罗。”他们齐声问候道。")),
            entry.examples,
        )
        assertEquals(
            listOf(DictionaryExample(text = "I also want to say a special hello to Diane.", source = "WHITEHOUSE")),
            entry.authorityExamples,
        )
        assertEquals(
            listOf(DictionaryExample(text = "Hello, good looking!", translation = "你好，帅哥！")),
            entry.mediaExamples,
        )
        assertEquals("en", entry.lang)
    }

    @Test
    fun `returns null when youdao only has an empty shell`() {
        assertNull(parse("qwertyuiop", """{"query":"qwertyuiop"}"""))
    }

    @Test
    fun `keeps the phonetic line together for the summary`() {
        val entry = parse("hello", PAYLOAD)!!

        assertEquals("英 [həˈləʊ] 美 [həˈloʊ] int. 喂，你好 n. 招呼，问候", entry.summaryLine())
    }

    @Test
    fun `only worth a lookup for words and short phrases`() {
        assertTrue(isDictionaryQuery("hello"))
        assertTrue(isDictionaryQuery("give up"))
        assertTrue(isDictionaryQuery("你好"))
        assertEquals(false, isDictionaryQuery("this is a full sentence that nobody looks up"))
        assertEquals(false, isDictionaryQuery(""))
    }

    private companion object {
        const val PAYLOAD = """
        {
          "lang": "en",
          "ec": {
            "word": [
              {
                "ukphone": "həˈləʊ",
                "usphone": "həˈloʊ",
                "ukspeech": "hello&type=1",
                "usspeech": "hello&type=2",
                "trs": [
                  {"tr": [{"l": {"i": ["int. 喂，你好"]}}]},
                  {"tr": [{"l": {"i": ["n. 招呼，问候"]}}]}
                ],
                "wfs": [
                  {"wf": {"name": "复数", "value": "hellos"}}
                ]
              }
            ]
          },
          "phrs": {
            "phrs": [
              {"phr": {"headword": {"l": {"i": "say hello"}}, "trs": [{"tr": {"l": {"i": "打招呼"}}}]}}
            ]
          },
          "syno": {
            "synos": [
              {"syno": {"pos": "int.", "tran": "喂；哈罗", "ws": [{"w": "hallo"}, {"w": "holloo"}]}}
            ]
          },
          "web_trans": {
            "web-translation": [
              {"key": "Hello", "trans": [{"value": "您好", "support": 1466, "summary": {"line": ["<b>您好</b>(Hello)"]}}]}
            ]
          },
          "blng_sents_part": {
            "sentence-pair": [
              {"sentence": "<b>\"Hello, Paul,\"</b> they chorused.", "sentence-translation": "“你好，保罗。”他们齐声问候道。"}
            ]
          },
          "auth_sents_part": {
            "sent": [
              {"foreign": "I also want to say a special <b>hello</b> to Diane.", "source": "<i>WHITEHOUSE</i>"}
            ]
          },
          "media_sents_part": {
            "sent": [
              {"eng": "<b>Hello</b>, good looking!", "chn": "你好，帅哥！<br>"}
            ]
          }
        }
        """
    }
}
