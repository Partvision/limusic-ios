package com.simohypers.limusic.expect

/**
 * Locale-aware formatting for the handful of places the UI prints a date or a number.
 *
 * Kotlin/Native has no `java.time`, `java.text` or `String.format`, and the two platforms should
 * still agree with the phone's language (a French build says "janvier", not "January"), so every
 * locale-sensitive format goes through these hooks. Parsing and arithmetic stay in
 * `kotlinx-datetime`/common code.
 */

/** The standalone name of [month] (1 = January), capitalized: "Janvier". */
expect fun monthName(month: Int): String

/** "Janvier 2025". */
expect fun monthYearName(month: Int, year: Int): String

/** The platform's medium date: "12 déc. 2026". */
expect fun mediumDateName(year: Int, month: Int, day: Int): String

/** The platform's long date: "12 décembre 2026". */
expect fun longDateName(year: Int, month: Int, day: Int): String

/** The platform's full date, weekday included: "samedi 12 décembre 2026". */
expect fun fullDateName(year: Int, month: Int, day: Int): String

/** [hour]:00 in the platform's short time format ("14:00", "2 PM"). */
expect fun localizedHour(hour: Int): String

/** [day] counted from 0 = Sunday, as a full or abbreviated weekday name. */
expect fun weekdayName(day: Int, full: Boolean): String

/** [value] with the locale's digit grouping: "1 234 567". */
expect fun groupedNumber(value: Long): String

/** [value] with exactly [decimals] fraction digits, in the locale's decimal format. */
expect fun decimalNumber(value: Double, decimals: Int): String

/** "2026-12-11 21:08:03", in the phone's time zone. */
expect fun timestampWithSeconds(epochMillis: Long): String

/** The grapheme clusters of [text], so a lyric animates by visible character, not code unit. */
expect fun graphemeClusters(text: String): List<String>

/** Collation that ignores case and accents, digit runs left to the caller. */
expect fun compareLocalized(a: String, b: String): Int

/** Whether every character of a held lyric word belongs to a separable script (Latin, Greek, Cyrillic, marks, digits, punctuation). */
expect fun isSeparableWord(text: String): Boolean

/**
 * Whether [text]'s base direction is left-to-right: the direction of its first strong character,
 * defaulting to LTR like `Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT`. Pure Kotlin so both platforms
 * split a Hebrew or Arabic lyric from a Latin translation the same way.
 */
fun isLeftToRight(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val code = text[i].code
        when {
            // Hebrew, Arabic, Syriac, Thaana, N'Ko, Samaritan, Mandaic and their presentation forms.
            code in 0x0590..0x05FF ||
                code in 0x0600..0x08FF ||
                code in 0xFB1D..0xFDFF ||
                code in 0xFE70..0xFEFF -> return false
            // Latin, Greek, Cyrillic, Armenian, Georgian, CJK and the rest of the strong-LTR ranges.
            code in 'A'.code..'Z'.code ||
                code in 'a'.code..'z'.code ||
                code in 0x00C0..0x02FF ||
                code in 0x0370..0x058F ||
                code in 0x0900..0x1FFF ||
                code in 0x2C00..0xD7FF ||
                code in 0xF900..0xFB17 ||
                code in 0xFF21..0xFF3A ||
                code in 0xFF41..0xFF5A -> return true
        }
        i++
    }
    return true
}
