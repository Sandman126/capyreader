package com.capyreader.desktop

import com.jocmp.capy.Account
import com.jocmp.capy.AccountManager
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.accounts.FaviconPolicy
import com.jocmp.capy.accounts.Source
import java.io.File

/**
 * Builds the capy data layer on the JVM: account storage under
 * `%APPDATA%\CapyReader`, one SQLite database per account, and a properties
 * file for account preferences.
 */
class DesktopEnvironment(rootDir: File = defaultRootDir()) {
    val rootDir: File = rootDir.apply { mkdirs() }

    private val cacheDir = File(this.rootDir, "cache").apply { mkdirs() }

    val accountManager = AccountManager(
        rootFolder = this.rootDir.toURI(),
        cacheDirectory = cacheDir.toURI(),
        databaseProvider = DesktopDatabaseProvider(this.rootDir),
        preferenceStoreProvider = FilePreferenceStoreProvider(this.rootDir),
        faviconPolicy = FaviconPolicy { true },
        clientCertManager = ClientCertManager { builder, _ -> builder },
        userAgent = { USER_AGENT },
        acceptLanguage = "en-US",
    )

    fun accounts(): List<Account> {
        return File(rootDir, "accounts")
            .listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { accountManager.findByID(it.name) }
            ?: emptyList()
    }

    fun feedbinAccount(email: String, password: String): Account {
        val id = accountManager.createAccount(
            username = email,
            password = password,
            url = "",
            source = Source.FEEDBIN,
        )

        return requireNotNull(accountManager.findByID(id))
    }

    fun minifluxAccount(url: String, token: String): Account {
        val id = accountManager.createAccount(
            username = "",
            password = token,
            url = url.trim().trimEnd('/'),
            source = Source.MINIFLUX_TOKEN,
        )

        return requireNotNull(accountManager.findByID(id))
    }

    /**
     * A local account keeps everything on this machine: the feed list is stored
     * locally and refreshed straight from the feed URLs, no sync service needed.
     */
    suspend fun localAccount(feedURL: String): Account {
        val id = accountManager.createAccount(
            username = "",
            password = "",
            url = feedURL.trim(),
            source = Source.LOCAL,
        )

        val account = requireNotNull(accountManager.findByID(id))

        account.addFeed(feedURL.trim())
        account.refresh()

        return account
    }

    fun remove(account: Account) {
        accountManager.removeAccount(account.id)
    }

    companion object {
        private const val USER_AGENT = "Capy Desktop/1.0 (+https://capyreader.com)"

        fun defaultRootDir(): File {
            val base = System.getenv("APPDATA")
                ?: System.getProperty("user.home")

            return File(base, "CapyReader")
        }
    }
}
