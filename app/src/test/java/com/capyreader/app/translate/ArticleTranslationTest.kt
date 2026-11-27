package com.capyreader.app.translate

import com.capyreader.app.preferences.AppPreferences
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ArticleTranslationTest {
    private lateinit var appPreferences: AppPreferences

    @Before
    fun setUp() {
        stopKoin()
        appPreferences = AppPreferences(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun reportsNothingUntilSwitchedOn() {
        val translation = ArticleTranslation(TranslationService(appPreferences))

        assertFalse(translation.enabled)
        assertNull(translation.translation("hello world"))

        translation.reportVisible(listOf("hello world"))

        assertNull(translation.translation("hello world"))
    }

    @Test
    fun reportsNothingWhenSwitchedOffAgain() {
        val translation = ArticleTranslation(TranslationService(appPreferences))

        translation.updateEnabled(true)
        translation.updateEnabled(false)

        assertFalse(translation.enabled)
        assertNull(translation.translation("hello world"))
    }

    @Test
    fun togglesTheFlag() {
        val translation = ArticleTranslation(TranslationService(appPreferences))

        translation.toggle()
        assertTrue(translation.enabled)

        translation.toggle()
        assertFalse(translation.enabled)
    }

    @Test
    fun onlyTranslatesKnownPhrases() {
        val translation = ArticleTranslation(TranslationService(appPreferences))

        translation.updateEnabled(true)

        assertNull(translation.translation("hello world"))
        assertNull(translation.translation("   "))
    }
}
