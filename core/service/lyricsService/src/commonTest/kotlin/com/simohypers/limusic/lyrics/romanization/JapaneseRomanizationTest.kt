package com.simohypers.limusic.lyrics.romanization

import com.simohypers.limusic.domain.data.model.lyrics.RomanizationLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What can be checked without an OS lexicon: the kana table's Hepburn corner cases, the way word
 * boundaries and particles are rebuilt, and which language an all-Han line is read as. The native
 * reading itself is [PlatformRomanizer]'s business and needs the device's system lexicon.
 */
class JapaneseRomanizationTest {
    @Test
    fun readableWordsPreserveOriginalText() {
        val words = JapaneseWordJoiner()
        words.append("", "私", "watashi")
        words.append("", "は", "ha")
        words.append("", "東京", "toukyou")
        words.append("", "へ", "he")
        words.append(" ", "Love", "Love")
        assertEquals("watashi wa toukyou e Love! 🎵", words.finish("! 🎵"))
    }

    @Test
    fun smallKanaAndHepburnConsonants() {
        assertEquals("matcha", KanaRomanizer.romanize("まっちゃ"))
        assertEquals("kitte", KanaRomanizer.romanize("キッテ"))
        assertEquals("shashin", KanaRomanizer.romanize("しゃしん"))
        assertEquals("shin'ya", KanaRomanizer.romanize("しんや"))
        assertEquals("shinyaku", KanaRomanizer.romanize("しにゃく"))
    }

    @Test
    fun longVowelsAndMixedTextStayReadable() {
        // Existing Android convention uses explicit vowels, not mandatory macrons.
        assertEquals("raamen", KanaRomanizer.romanize("ラーメン"))
        assertEquals("toukyou", KanaRomanizer.romanize("とうきょう"))
        assertEquals("Love ai! 2026 🎵", KanaRomanizer.romanize("Love あい! 2026 🎵"))
    }

    @Test
    fun hanOnlyLinesRespectLanguageSelection() {
        val ja = RomanizationLanguage.JAPANESE
        val zh = RomanizationLanguage.CHINESE
        assertEquals(LineScript.JAPANESE, romanizationScript("東京", setOf(ja)))
        assertEquals(LineScript.HAN, romanizationScript("東京", setOf(zh)))
        assertEquals(
            if (PlatformRomanizer.supportsChinese()) LineScript.HAN else LineScript.JAPANESE,
            romanizationScript("東京", setOf(ja, zh)),
        )
        assertNull(LyricsRomanizer.romanize("hello", setOf(ja)))
        assertNull(LyricsRomanizer.romanize("東京", emptySet()))
    }
}
