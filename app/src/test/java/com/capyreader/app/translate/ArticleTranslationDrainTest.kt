package com.capyreader.app.translate

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A fast scroll reports phrases faster than a request can finish; those reports must not
 * keep restarting the debounce until the scrolling stops, or the list shows untranslated
 * rows for as long as the finger keeps moving.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArticleTranslationDrainTest {
    private val service = mockk<TranslationService>()

    @Test
    fun translatesWhileTheScrollKeepsReporting() = runTest {
        coEvery { service.translate(any()) } answers {
            Result.success(firstArg<List<String>>().associateWith { "译:$it" })
        }
        val translation = ArticleTranslation(service, scope = backgroundScope)
        translation.updateEnabled(true)

        translation.reportVisible(listOf("one"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("two"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("three"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("four"))

        advanceUntilIdle()

        assertEquals("译:one", translation.translation("one"))
        assertEquals("译:two", translation.translation("two"))
        assertEquals("译:three", translation.translation("three"))
        assertEquals("译:four", translation.translation("four"))
    }

    @Test
    fun asksAgainAfterBeingSwitchedOffAndOn() = runTest {
        coEvery { service.translate(any()) } answers {
            Result.success(firstArg<List<String>>().associateWith { "译:$it" })
        }
        val translation = ArticleTranslation(service, scope = backgroundScope)

        translation.updateEnabled(true)
        translation.reportVisible(listOf("one"))
        translation.updateEnabled(false)
        advanceUntilIdle()

        assertNull(translation.translation("one"))

        translation.updateEnabled(true)
        translation.reportVisible(listOf("one"))
        advanceUntilIdle()

        assertEquals("译:one", translation.translation("one"))
    }

    @Test
    fun skipsPhrasesItAlreadyHas() = runTest {
        coEvery { service.translate(any()) } answers {
            Result.success(firstArg<List<String>>().associateWith { "译:$it" })
        }
        val translation = ArticleTranslation(service, scope = backgroundScope)
        translation.updateEnabled(true)

        translation.reportVisible(listOf("one", "two"))
        advanceUntilIdle()
        translation.reportVisible(listOf("two", "three"))
        advanceUntilIdle()

        assertEquals("译:one", translation.translation("one"))
        assertEquals("译:two", translation.translation("two"))
        assertEquals("译:three", translation.translation("three"))
    }
}
