package com.capyreader.app.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChineseTextTest {
    @Test
    fun recognisesChinese() {
        assertTrue("这是一篇中文文章".containsChinese())
        assertTrue("中文".containsChinese())
        assertTrue(" 段落 ".containsChinese())
    }

    @Test
    fun recognisesEnglish() {
        assertFalse("This is an English article".containsChinese())
        assertFalse("".containsChinese())
    }

    @Test
    fun aSingleChineseCharacterIsEnough() {
        assertTrue("The word 中文 shows up once".containsChinese())
    }

    @Test
    fun leavesJapaneseAloneBecauseOfItsKana() {
        assertFalse("これは日本語の記事です".containsChinese())
        assertFalse("カタカナ".containsChinese())
    }

    @Test
    fun ignoresPunctuationAndDigits() {
        assertFalse("1234, 5678. 90%".containsChinese())
        assertFalse("——…“”".containsChinese())
    }
}
