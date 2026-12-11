package com.simohypers.limusic.expect

import java.text.BreakIterator
import java.text.Collator
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

actual fun monthName(month: Int): String =
    java.time.Month
        .of(month)
        .getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

actual fun monthYearName(month: Int, year: Int): String =
    DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()).format(LocalDate.of(year, month, 1))

actual fun mediumDateName(year: Int, month: Int, day: Int): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.of(year, month, day))

actual fun longDateName(year: Int, month: Int, day: Int): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(LocalDate.of(year, month, day))

actual fun fullDateName(year: Int, month: Int, day: Int): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(LocalDate.of(year, month, day))

actual fun localizedHour(hour: Int): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(LocalTime.of(hour % 24, 0))

actual fun weekdayName(day: Int, full: Boolean): String =
    DayOfWeek
        .of(if (day == 0) 7 else day)
        .getDisplayName(if (full) TextStyle.FULL else TextStyle.SHORT, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }

actual fun groupedNumber(value: Long): String = NumberFormat.getIntegerInstance().format(value)

actual fun decimalNumber(value: Double, decimals: Int): String =
    NumberFormat.getNumberInstance().apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }.format(value)

actual fun timestampWithSeconds(epochMillis: Long): String =
    DateTimeFormatter
        .ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))

actual fun graphemeClusters(text: String): List<String> {
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    val out = mutableListOf<String>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        out += text.substring(start, end)
        start = end
        end = iterator.next()
    }
    return out
}

actual fun compareLocalized(a: String, b: String): Int = collator.compare(a, b)

actual fun isSeparableWord(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val script = Character.UnicodeScript.of(cp)
        val ok =
            script == Character.UnicodeScript.LATIN ||
                script == Character.UnicodeScript.GREEK ||
                script == Character.UnicodeScript.CYRILLIC ||
                when (Character.getType(cp).toByte()) {
                    Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK,
                    Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
                    Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION,
                    -> true
                    else -> false
                }
        if (!ok) return false
        i += Character.charCount(cp)
    }
    return true
}

private val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
