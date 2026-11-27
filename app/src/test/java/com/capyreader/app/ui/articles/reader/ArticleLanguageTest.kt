package com.capyreader.app.ui.articles.reader

import com.jocmp.capy.Article
import java.time.ZonedDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleLanguageTest {
    private fun article(title: String) = Article(
        id = "1",
        feedID = "1",
        title = title,
        author = null,
        contentHTML = "",
        url = null,
        summary = "",
        imageURL = null,
        updatedAt = ZonedDateTime.now(),
        publishedAt = ZonedDateTime.now(),
        read = false,
        starred = false,
    )

    @Test
    fun aChineseTitleMakesTheWholeArticleChinese() {
        assertTrue(article("中文标题").isWrittenInChinese(flattened = null))
    }

    @Test
    fun anEnglishTitleIsLeftTranslatable() {
        assertFalse(article("An English title").isWrittenInChinese(flattened = null))
    }
}
