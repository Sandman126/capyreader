package com.capyreader.desktop

import com.jocmp.capy.ArticleStatus
import com.jocmp.capy.articles.SortOrder
import com.jocmp.capy.persistence.ArticleRecords
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopEnvironmentTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun localAccountStoresArticlesFromAFeed() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/feed.xml") { exchange ->
            val body = FEED.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/rss+xml; charset=utf-8")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val feedURL = "http://127.0.0.1:${server.address.port}/feed.xml"
            val environment = DesktopEnvironment(folder.newFolder("capy"))

            val account = environment.localAccount(feedURL)

            val feeds = account.feeds.first()
            assertEquals(listOf("Desktop fixture"), feeds.map { it.title })

            val articles = ArticleRecords(account.database)
                .byStatus
                .all(
                    status = ArticleStatus.UNREAD,
                    limit = 10,
                    offset = 0,
                    sortOrder = SortOrder.NEWEST_FIRST,
                )
                .executeAsList()

            assertEquals(listOf("Hello from the fixture"), articles.map { it.title })

            val databaseFile = File(environment.rootDir, "accounts/${account.id}/capy.db")
            assertTrue(databaseFile.isFile, "expected the account database at $databaseFile")
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        val FEED = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <title>Desktop fixture</title>
                <link>http://127.0.0.1/feed.xml</link>
                <description>Fixture feed for the desktop module</description>
                <item>
                  <title>Hello from the fixture</title>
                  <link>http://127.0.0.1/articles/1.html</link>
                  <guid>desktop-fixture-1</guid>
                  <description>Body text</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()
    }
}
