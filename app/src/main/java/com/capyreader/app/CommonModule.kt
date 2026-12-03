package com.capyreader.app

import android.webkit.WebSettings
import com.capyreader.app.common.AndroidDatabaseProvider
import com.capyreader.app.common.AndroidClientCertManager
import com.capyreader.app.common.AppFaviconPolicy
import com.capyreader.app.common.SharedPreferenceStoreProvider
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.refresher.RefreshScheduler
import com.capyreader.app.translate.ArticleTranslation
import com.capyreader.app.translate.ObsidianNoteWriter
import com.capyreader.app.translate.TranslationService
import com.capyreader.app.translate.YoudaoDictionary
import com.jocmp.capy.AccountManager
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.DatabaseProvider
import com.jocmp.capy.PreferenceStoreProvider
import com.jocmp.capy.accounts.httpClientBuilder
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import java.util.Locale

internal val common = module {
    single<OkHttpClient> {
        httpClientBuilder(cachePath = androidContext().cacheDir.toURI()).build()
    }
    single<PreferenceStoreProvider> { SharedPreferenceStoreProvider(get()) }
    single<DatabaseProvider> { AndroidDatabaseProvider(context = get()) }
    single<ClientCertManager> { AndroidClientCertManager(context = get()) }
    single {
        val userAgent = lazy { WebSettings.getDefaultUserAgent(androidContext()) }
        AccountManager(
            rootFolder = androidContext().filesDir.toURI(),
            databaseProvider = get(),
            cacheDirectory = androidContext().cacheDir.toURI(),
            preferenceStoreProvider = get(),
            faviconPolicy = AppFaviconPolicy(get()),
            clientCertManager = get(),
            userAgent = { userAgent.value },
            acceptLanguage = Locale.getDefault().toAcceptLanguageTag(),
        )
    }
    single { AppPreferences(get()) }
    single { TranslationService(get()) }
    single { YoudaoDictionary() }
    single { ArticleTranslation(get()) }
    single { ObsidianNoteWriter(androidContext(), get(), get()) }
    single { RefreshScheduler(get(), get()) }
}

private fun Locale.toAcceptLanguageTag(): String {
    val primary = toLanguageTag()
    val language = language
    return if (primary != language) {
        "$primary,$language;q=0.9"
    } else {
        primary
    }
}
