@file:OptIn(ExperimentalForeignApi::class)

package com.simohypers.limusic.expect.ui

import coil3.size.Size
import coil3.transform.Transformation
import com.simohypers.limusic.ui.screen.player.content.immersive.CoverPreBlur
import com.simohypers.limusic.ui.screen.player.content.immersive.CoverPreBlurSpec
import kotlinx.cinterop.ExperimentalForeignApi
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.max

internal actual fun coverPreBlurTransformation(spec: CoverPreBlurSpec): Transformation = CoverPreBlurTransformation(spec)

// Coil's Transformation compares by cacheKey, so a fresh instance for the same spec is the same request.
private class CoverPreBlurTransformation(
    private val spec: CoverPreBlurSpec,
) : Transformation() {
    override val cacheKey: String = spec.cacheKey

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap {
        val width = spec.width
        val height = spec.height
        val out =
            Bitmap().apply {
                allocN32Pixels(width, height, opaque = false)
            }
        val canvas = Canvas(out)
        val paint = Paint().apply { isAntiAlias = true }
        val image = Image.makeFromBitmap(input)
        try {
            drawCropped(canvas, image, paint)
            if (spec.mirrored) {
                // Upside down right below the picture, as a scaleY = -1 layer one picture lower draws it.
                canvas.save()
                canvas.translate(0f, 2f * spec.pictureHeight)
                canvas.scale(1f, -1f)
                drawCropped(canvas, image, paint)
                canvas.restore()
            }
        } finally {
            image.close()
        }

        val pixels = out.readPixels()?.toArgbInts() ?: return out
        CoverPreBlur.render(pixels, width, height, spec)
        out.installPixels(out.imageInfo, pixels.toBgraBytes(), width * 4)
        return out
    }

    // The picture cropped to fill (0, 0, pictureWidth, pictureHeight), centred: ContentScale.Crop.
    private fun drawCropped(
        canvas: Canvas,
        image: Image,
        paint: Paint,
    ) {
        val sourceWidth = image.width.toFloat()
        val sourceHeight = image.height.toFloat()
        if (sourceWidth <= 0f || sourceHeight <= 0f) return
        val pictureWidth = spec.pictureWidth
        val pictureHeight = spec.pictureHeight
        val scale = max(pictureWidth / sourceWidth, pictureHeight / sourceHeight)
        val drawnWidth = sourceWidth * scale
        val drawnHeight = sourceHeight * scale
        val dst =
            Rect.makeXYWH(
                (pictureWidth - drawnWidth) / 2f,
                (pictureHeight - drawnHeight) / 2f,
                drawnWidth,
                drawnHeight,
            )
        canvas.save()
        canvas.clipRect(Rect.makeWH(pictureWidth, pictureHeight))
        canvas.drawImageRect(
            image = image,
            src = Rect.makeWH(sourceWidth, sourceHeight),
            dst = dst,
            samplingMode = SamplingMode.LINEAR,
            paint = paint,
            strict = true,
        )
        canvas.restore()
    }
}

/** N32 premultiplied bytes are B, G, R, A in memory, i.e. 0xAARRGGBB when read little-endian. */
private fun ByteArray.toArgbInts(): IntArray =
    IntArray(size / 4) { i ->
        val offset = i * 4
        (this[offset].toInt() and 0xFF) or
            ((this[offset + 1].toInt() and 0xFF) shl 8) or
            ((this[offset + 2].toInt() and 0xFF) shl 16) or
            ((this[offset + 3].toInt() and 0xFF) shl 24)
    }

private fun IntArray.toBgraBytes(): ByteArray {
    val out = ByteArray(size * 4)
    for (i in indices) {
        val pixel = this[i]
        val offset = i * 4
        out[offset] = (pixel and 0xFF).toByte()
        out[offset + 1] = ((pixel ushr 8) and 0xFF).toByte()
        out[offset + 2] = ((pixel ushr 16) and 0xFF).toByte()
        out[offset + 3] = ((pixel ushr 24) and 0xFF).toByte()
    }
    return out
}
