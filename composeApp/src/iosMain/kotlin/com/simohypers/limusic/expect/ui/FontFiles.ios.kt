package com.simohypers.limusic.expect.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Typeface as ComposeTypeface
import com.simohypers.limusic.expect.documentsSubdirectory
import com.simohypers.limusic.expect.filePathOf
import com.simohypers.limusic.expect.safeFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toPath
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

/**
 * iOS fonts are loaded straight from their file through Skia, so the family holds one typeface.
 * Compose synthesises the other weights from it, exactly as the system does for a single-weight
 * family.
 */
actual fun fileFontFamily(path: String): FontFamily? {
    val bytes = runCatching { FileSystem.SYSTEM.read(path.toPath()) { readByteArray() } }.getOrNull() ?: return null
    val typeface = runCatching { FontMgr.default.makeFromData(Data.makeFromBytes(bytes), 0) }.getOrNull() ?: return null
    return FontFamily(ComposeTypeface(typeface, alias = path))
}

actual suspend fun importFontFile(uri: String): String? =
    withContext(Dispatchers.Default) {
        runCatching {
            val source = filePathOf(uri)
            val bytes = FileSystem.SYSTEM.read(source.toPath()) { readByteArray() }
            // Checked before writing: a file Skia cannot read would fail the first time text lays out.
            FontMgr.default.makeFromData(Data.makeFromBytes(bytes), 0) ?: return@runCatching null
            val name = safeFileName(source.substringAfterLast('/'))
            val path = "${documentsSubdirectory("fonts")}/$name"
            FileSystem.SYSTEM.write(path.toPath()) { write(bytes) }
            path
        }.getOrNull()
    }

actual fun deleteFontFile(path: String) {
    runCatching { FileSystem.SYSTEM.delete(path.toPath(), mustExist = false) }
}
