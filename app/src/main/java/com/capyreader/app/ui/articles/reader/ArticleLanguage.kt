package com.capyreader.app.ui.articles.reader

import com.capyreader.app.translate.containsChinese
import com.jocmp.capy.Article
import com.jocmp.mallet.LinearArticle

/**
 * Whether the article is already written in Chinese, in which case translating it would
 * only hand the same text back.
 *
 * One Han character is enough, as asked: a Chinese article must never reach the endpoint.
 */
internal fun Article.isWrittenInChinese(flattened: LinearArticle?): Boolean {
    if (title.containsChinese()) {
        return true
    }

    return flattened
        ?.elements
        .orEmpty()
        .any { element -> element.translatableText()?.containsChinese() == true }
}
