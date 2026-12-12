package com.capyreader.desktop

import com.jocmp.capy.ArticleStatus
import com.jocmp.capy.articles.SortOrder
import com.jocmp.capy.persistence.ArticleRecords
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Developer helper: seeds a local account from a feed URL so the desktop
 * preview has something to show without a sync service.
 *
 *     ./gradlew :desktop:run -PmainClass=com.capyreader.desktop.SeedMainKt -Pfeed=http://…
 */
fun main(args: Array<String>) = runBlocking {
    val feedURL = args.firstOrNull() ?: error("usage: SeedMain <feed-url>")
    val environment = DesktopEnvironment()
    val account = environment.localAccount(feedURL)

    val feeds = account.feeds.first()
    val articles = ArticleRecords(account.database)
        .byStatus
        .all(
            status = ArticleStatus.UNREAD,
            limit = 200,
            offset = 0,
            sortOrder = SortOrder.NEWEST_FIRST,
        )
        .executeAsList()

    println("account=${account.id} source=${account.source}")
    println("feeds=${feeds.map { it.title }}")
    println("articles=${articles.map { it.title }}")
}
