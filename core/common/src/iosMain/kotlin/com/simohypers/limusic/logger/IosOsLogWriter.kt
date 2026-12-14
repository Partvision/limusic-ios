package com.simohypers.limusic.logger

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Message
import co.touchlab.kermit.MessageStringFormatter
import co.touchlab.kermit.OSLogWriter
import co.touchlab.kermit.Severity
import co.touchlab.kermit.Tag

/**
 * Apple's unified log as a second sink beside `app.log`.
 *
 * Console.app and `log stream` can then follow the app while it runs, with the subsystem and one
 * category per part of the app (`boot`, `player`, `network`, `ui`). The file log stays the thing a
 * bug report attaches: unified-log entries are bounded and private by default.
 *
 * Messages are public so they show up without a logging profile, so query strings — signed
 * googlevideo URLs, Discord codes, room invites — and the usual token/cookie assignments are
 * stripped first. The file log keeps the full line.
 */
fun iosOsLogWriter(): LogWriter = CategoryOsLogWriter()

private const val SUBSYSTEM = "com.simohypers.limusic"

private class CategoryOsLogWriter : LogWriter() {
    private val boot = SafeOsLogWriter("boot")
    private val player = SafeOsLogWriter("player")
    private val network = SafeOsLogWriter("network")
    private val ui = SafeOsLogWriter("ui")

    override fun log(
        severity: Severity,
        message: String,
        tag: String,
        throwable: Throwable?,
    ) {
        writerFor(tag).log(severity, message, tag, throwable)
    }

    private fun writerFor(tag: String): OSLogWriter =
        when {
            tag in BOOT_TAGS -> boot
            tag.startsWithAny(PLAYER_PREFIXES) -> player
            tag.startsWithAny(NETWORK_PREFIXES) -> network
            else -> ui
        }
}

private class SafeOsLogWriter(
    category: String,
) : OSLogWriter(
        messageStringFormatter = OsLogFormatter,
        subsystem = SUBSYSTEM,
        category = category,
        publicLogging = true,
    ) {
    override fun callLog(
        severity: Severity,
        message: String,
        throwable: Throwable?,
    ) {
        // The stack trace would otherwise go through the default, unsanitised path.
        val text = if (throwable == null) message else "$message\n${throwable.stackTraceToString()}"
        super.callLog(severity, redactSecrets(text), null)
    }
}

private object OsLogFormatter : MessageStringFormatter {
    override fun formatMessage(
        severity: Severity?,
        tag: Tag?,
        message: Message,
    ): String = "${tag?.tag.orEmpty()}: ${redactSecrets(message.message)}"
}

private val BOOT_TAGS = setOf("App", "Boot", "Crash")

private val PLAYER_PREFIXES =
    listOf("AvPlayer", "MediaService", "NowPlaying", "Player", "Stream")

private val NETWORK_PREFIXES =
    listOf("Auth", "CommonRepository", "Download", "Http", "LastFm", "ListenTogether", "Lyrics", "YouTube")

private fun String.startsWithAny(prefixes: List<String>): Boolean = prefixes.any { startsWith(it) }

/** A URL loses its query and fragment: the signed part never reaches a public log. */
private val URL_WITH_QUERY = Regex("(https?://[^\\s?#]+)[?#][^\\s]*")

/** `Bearer …` and the query names that carry credentials. */
private val BEARER = Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+")
private val ASSIGNMENT =
    Regex(
        "(?i)\\b(access_token|refresh_token|token|authorization|cookie|password|code|sig|signature|key|po_token|visitor_data|cpn)=([^&\\s,;]+)",
    )

internal fun redactSecrets(text: String): String =
    text
        .replace(URL_WITH_QUERY, "$1?[redacted]")
        .replace(BEARER, "Bearer [redacted]")
        .replace(ASSIGNMENT, "$1=[redacted]")
