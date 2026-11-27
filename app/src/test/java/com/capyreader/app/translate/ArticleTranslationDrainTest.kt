package com.capyreader.app.translate

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A fast scroll reports phrases faster than a request can finish; those reports must not
 * keep restarting the debounce until the scrolling stops, or the list shows untranslated
 * rows for as long as the finger keeps moving.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArticleTranslationDrainTest {
    private val service = mockk<TranslationService>()

    private fun TestScope.newTranslation(now: () -> Long = System::currentTimeMillis) =
        ArticleTranslation(
            service = service,
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
            now = now,
        )

    private fun answersWithTranslations() {
        coEvery { service.translate(any<List<String>>()) } answers {
            Result.success(firstArg<List<String>>().associateWith { "译:$it" })
        }
    }

    @Test
    fun translatesWhileTheScrollKeepsReporting() = runTest {
        answersWithTranslations()
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("one"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("two"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("three"))
        advanceTimeBy(40)
        translation.reportVisible(listOf("four"))

        advanceUntilIdle()

        assertEquals(translation.error, null)
        assertEquals("译:one", translation.translation("one"))
        assertEquals("译:two", translation.translation("two"))
        assertEquals("译:three", translation.translation("three"))
        assertEquals("译:four", translation.translation("four"))
    }

    @Test
    fun asksAgainAfterBeingSwitchedOffAndOn() = runTest {
        answersWithTranslations()
        val translation = newTranslation()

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
    fun asksAgainWhenThePhraseShowsUpAfterAFailure() = runTest {
        var fails = true
        coEvery { service.translate(any<List<String>>()) } answers {
            if (fails) {
                Result.failure(IllegalStateException("boom"))
            } else {
                Result.success(firstArg<List<String>>().associateWith { "译:$it" })
            }
        }
        var clock = 0L
        val translation = newTranslation(now = { clock })

        translation.updateEnabled(true)
        translation.reportVisible(listOf("one"))
        advanceUntilIdle()

        assertNull(translation.translation("one"))

        // Cooldown: showing up again right away must not hammer the endpoint.
        translation.reportVisible(listOf("one"))
        advanceUntilIdle()

        coVerify(exactly = 1) { service.translate(any<List<String>>()) }

        // Scrolling back to it later asks again.
        clock = 6_000L
        fails = false
        translation.reportVisible(listOf("one"))
        advanceUntilIdle()

        assertEquals("译:one", translation.translation("one"))
    }

    @Test
    fun skipsPhrasesItAlreadyHas() = runTest {
        answersWithTranslations()
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("one", "two"))
        advanceUntilIdle()
        translation.reportVisible(listOf("two", "three"))
        advanceUntilIdle()

        assertEquals("译:one", translation.translation("one"))
        assertEquals("译:two", translation.translation("two"))
        assertEquals("译:three", translation.translation("three"))
    }

    /** The reader shows a spinner while a request is on its way, and only then. */
    @Test
    fun marksWhenARequestIsOnItsWay() = runTest {
        coEvery { service.translate(any<List<String>>()) } coAnswers {
            delay(50)
            Result.success(firstArg<List<String>>().associateWith { "译:$it" })
        }
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("one"))
        advanceTimeBy(40)

        assertFalse(translation.isTranslating)

        advanceTimeBy(120)

        assertTrue(translation.isTranslating)

        advanceUntilIdle()

        assertFalse(translation.isTranslating)
        assertEquals("译:one", translation.translation("one"))
    }

    /** A fling throws rows past; their titles must not spend a request. */
    @Test
    fun dropsQueuedPhrasesAndAsksAgainWhenTheyShowUpLater() = runTest {
        answersWithTranslations()
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("flown-past"))
        translation.discardQueued()
        advanceUntilIdle()

        coVerify(exactly = 0) { service.translate(any<List<String>>()) }
        assertNull(translation.translation("flown-past"))

        // The row came back on screen once the list stopped.
        translation.reportVisible(listOf("flown-past"))
        advanceUntilIdle()

        assertEquals("译:flown-past", translation.translation("flown-past"))
    }

    /** Chinese text is left alone: the endpoint would hand it straight back. */
    @Test
    fun leavesTextThatIsAlreadyChineseAlone() = runTest {
        answersWithTranslations()
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("这是一篇中文文章", "这是一段中文正文"))
        advanceUntilIdle()

        coVerify(exactly = 0) { service.translate(any<List<String>>()) }
        assertNull(translation.translation("这是一篇中文文章"))
    }

    @Test
    fun stillTranslatesTheEnglishBesideChinese() = runTest {
        answersWithTranslations()
        val translation = newTranslation()
        translation.updateEnabled(true)

        translation.reportVisible(listOf("这是一篇中文文章", "an English row"))
        advanceUntilIdle()

        assertEquals("译:an English row", translation.translation("an English row"))
        assertNull(translation.translation("这是一篇中文文章"))
    }
}
