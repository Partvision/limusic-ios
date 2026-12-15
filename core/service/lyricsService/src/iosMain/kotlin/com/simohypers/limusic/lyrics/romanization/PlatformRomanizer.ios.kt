@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.simohypers.limusic.lyrics.romanization

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.useContents
import platform.CoreFoundation.CFGetTypeID
import platform.CoreFoundation.CFLocaleCreate
import platform.CoreFoundation.CFRangeMake
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.CFStringGetCString
import platform.CoreFoundation.CFStringGetLength
import platform.CoreFoundation.CFStringGetMaximumSizeForEncoding
import platform.CoreFoundation.CFStringGetTypeID
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFStringTokenizerAdvanceToNextToken
import platform.CoreFoundation.CFStringTokenizerCopyCurrentTokenAttribute
import platform.CoreFoundation.CFStringTokenizerCreate
import platform.CoreFoundation.CFStringTokenizerGetCurrentTokenRange
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.CoreFoundation.kCFStringTokenizerAttributeLatinTranscription
import platform.CoreFoundation.kCFStringTokenizerUnitWord

/**
 * Reads Japanese through the system lexicon and writes it in Latin letters.
 *
 * `CFStringTokenizer` is asked for word units with an explicit `ja_JP` locale and, per token, for
 * its `LatinTranscription`. That is the only part of Japanese romanization a table cannot do: a
 * kanji's reading depends on the words around it (生 is *nama*, *sei* or *u*), so this is a
 * contextual reading, not a per-character map. Everything the tokenizer returns is already kana or
 * Latin; kana that comes back untranscribed falls through the shared [KanaRomanizer], which needs
 * no library at all.
 *
 * The system lexicon is local and ships with iOS: no dictionary to download, no new dependency.
 * Return null when there is nothing to romanize, which every caller reads as "leave the line as
 * it is" rather than an error.
 */
internal actual object PlatformRomanizer {
    /** iOS exposes no pinyin lexicon; Han-only lines still get a Japanese reading instead. */
    actual fun supportsChinese(): Boolean = false

    actual fun japanese(line: String): String? = runCatching { japaneseReading(line) }.getOrNull()

    /** Chinese still needs a lexicon iOS does not expose; the line is left alone. */
    actual fun chinese(line: String): String? = null
}

private fun japaneseReading(line: String): String? =
    memScoped {
        val text = CFStringCreateWithCString(null, line.cstr.ptr, kCFStringEncodingUTF8) ?: return@memScoped null
        try {
            val localeName = CFStringCreateWithCString(null, "ja_JP".cstr.ptr, kCFStringEncodingUTF8) ?: return@memScoped null
            val locale =
                try {
                    CFLocaleCreate(null, localeName)
                } finally {
                    CFRelease(localeName)
                } ?: return@memScoped null
            try {
                val tokenizer =
                    CFStringTokenizerCreate(
                        null,
                        text,
                        CFRangeMake(0, CFStringGetLength(text)),
                        kCFStringTokenizerUnitWord.toULong(),
                        locale,
                    ) ?: return@memScoped null
                try {
                    val result = JapaneseWordJoiner()
                    var end = 0
                    while (CFStringTokenizerAdvanceToNextToken(tokenizer) != 0uL) {
                        val range = CFStringTokenizerGetCurrentTokenRange(tokenizer)
                        val start = range.useContents { location.toInt() }
                        val nextEnd = range.useContents { (location + length).toInt() }
                        // CFRange and Kotlin substring both count UTF-16 units, so the gaps keep
                        // punctuation, spaces, emoji and Latin text exactly where they were.
                        val gap = line.substring(end, start)
                        val surface = line.substring(start, nextEnd)
                        val reading =
                            if (surface.any { it.isHan() || it.isKana() }) {
                                val attribute =
                                    CFStringTokenizerCopyCurrentTokenAttribute(
                                        tokenizer,
                                        kCFStringTokenizerAttributeLatinTranscription,
                                    )
                                if (attribute == null) {
                                    null
                                } else {
                                    try {
                                        if (CFGetTypeID(attribute) != CFStringGetTypeID()) {
                                            null
                                        } else {
                                            val string: CFStringRef = attribute.reinterpret()
                                            val size =
                                                CFStringGetMaximumSizeForEncoding(
                                                    CFStringGetLength(string),
                                                    kCFStringEncodingUTF8,
                                                ) + 1
                                            val buffer = allocArray<ByteVar>(size.toInt())
                                            if (CFStringGetCString(string, buffer, size, kCFStringEncodingUTF8)) {
                                                buffer.toKString()
                                            } else {
                                                null
                                            }
                                        }
                                    } finally {
                                        CFRelease(attribute)
                                    }
                                }
                            } else {
                                null
                            }
                        result.append(gap, surface, reading ?: KanaRomanizer.romanize(surface))
                        end = nextEnd
                    }
                    result.finish(line.substring(end)).takeIf { it.isNotBlank() && it != line }
                } finally {
                    CFRelease(tokenizer)
                }
            } finally {
                CFRelease(locale)
            }
        } finally {
            CFRelease(text)
        }
    }
