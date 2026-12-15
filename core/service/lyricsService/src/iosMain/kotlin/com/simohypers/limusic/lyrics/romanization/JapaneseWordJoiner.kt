package com.simohypers.limusic.lyrics.romanization

/**
 * Rebuilds a romanized line token by token without losing what the tokenizer skipped.
 *
 * Two details matter. Latin readings of adjacent Japanese tokens would otherwise run together
 * ("kyouha" from 今日は), so a space is inserted at a boundary that was not in the original; and the
 * particles は, へ and を are read *wa*, *e* and *o* when they stand alone, which the system
 * transcription sometimes leaves as their dictionary spelling. Both only apply at token
 * boundaries, so はし is still *hashi* and へや is still *heya*.
 */
internal class JapaneseWordJoiner {
    private val result = StringBuilder()
    private var previousJapanese = false

    fun append(
        gap: String,
        surface: String,
        reading: String,
    ) {
        val japanese = surface.any { it.isKana() || it.isHan() }
        result.append(gap)
        if (gap.isEmpty() &&
            (previousJapanese || japanese) &&
            result.lastOrNull()?.isLetter() == true &&
            reading.firstOrNull()?.isLetter() == true
        ) {
            result.append(' ')
        }
        val spoken =
            if (previousJapanese && gap.all { it.isWhitespace() }) {
                when (surface) {
                    "は" -> "wa"
                    "へ" -> "e"
                    "を" -> "o"
                    else -> reading
                }
            } else {
                reading
            }
        result.append(spoken)
        previousJapanese = japanese
    }

    fun finish(tail: String): String = result.append(tail).toString()
}
