package com.simohypers.limusic.diagnostics

import com.simohypers.limusic.logger.Logger
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use
import platform.Foundation.NSDate
import platform.Foundation.NSException
import platform.Foundation.NSSetUncaughtExceptionHandler

/**
 * Crash reports without a third-party SDK: the last uncaught Kotlin or Objective-C exception is
 * written to `logs/crash.log` while the process dies, then folded into `app.log` at the next
 * launch so **Report a bug** carries it without any extra step.
 *
 * Signal-level crashes (segfaults, watchdog kills, OOM) never reach either hook. The boot trace
 * still names the last startup step, and `boot.log` is attached to bug reports too.
 */
private var crashDirectory: String? = null
private var installed = false

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
fun installCrashReporter(directory: String) {
    if (installed) return
    installed = true
    crashDirectory = directory

    setUnhandledExceptionHook { throwable ->
        recordCrash("uncaught Kotlin exception", throwable.stackTraceToString())
        // The hook replaces the default handler's termination, so reproduce it after recording.
        terminateWithUnhandledException(throwable)
    }
    NSSetUncaughtExceptionHandler(nsExceptionHandler)
}

/**
 * Appends the crash to `crash.log`. Deliberately plain and synchronous: the process is going away,
 * so there is no queue to drain and a failure here must stay silent rather than replace the crash.
 */
private fun recordCrash(
    kind: String,
    detail: String,
) {
    val directory = crashDirectory ?: return
    runCatching {
        val path = "$directory/crash.log".toPath()
        FileSystem.SYSTEM.appendingSink(path).buffer().use { sink ->
            sink.writeUtf8("${NSDate().description} $kind\n")
            sink.writeUtf8(detail)
            sink.writeUtf8("\n\n")
        }
    }
}

/**
 * Moves a report left by an earlier run into the normal log, then deletes it. Called once the file
 * logging is on and before anything else can fail, so the lines sit at the top of a bug report.
 */
fun flushCrashReport() {
    val directory = crashDirectory ?: return
    val path = "$directory/crash.log".toPath()
    runCatching {
        if (!FileSystem.SYSTEM.exists(path)) return
        val text = FileSystem.SYSTEM.read(path) { readUtf8() }
        // A pathological report should not crowd everything else out of the bug form.
        Logger.e("Crash", "previous run ended with an uncaught exception:\n${text.takeLast(40_000)}")
        FileSystem.SYSTEM.delete(path)
    }
}

@OptIn(ExperimentalForeignApi::class)
private val nsExceptionHandler =
    staticCFunction { exception: NSException? ->
        val name = exception?.name ?: "NSException"
        val reason = exception?.reason ?: "no reason"
        val symbols = exception?.callStackSymbols?.joinToString("\n").orEmpty()
        recordCrash("uncaught $name", buildString {
            appendLine(reason)
            append(symbols)
        })
    }
