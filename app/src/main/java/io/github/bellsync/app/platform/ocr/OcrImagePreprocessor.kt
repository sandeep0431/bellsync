package io.github.bellsync.app.platform.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Selective, zero-dependency on-device image preprocessor.
 * Leaves the original image untouched and only applies filters triggered by [OcrQualityReport].
 */
object OcrImagePreprocessor {

    private const val TARGET_MIN_SHORT_SIDE = 1100
    private const val TARGET_MAX_LONG_SIDE = 2048

    fun preprocessIfNeeded(source: Bitmap, report: OcrQualityReport): Bitmap {
        var current = source
        var ownsCurrent = false

        // 1. Appropriate resizing (upscale tiny images, cap huge images)
        val shortSide = min(current.width, current.height).coerceAtLeast(1)
        val longSide = max(current.width, current.height).coerceAtLeast(1)
        val scale = when {
            shortSide < 600 -> min(2.5f, TARGET_MIN_SHORT_SIDE.toFloat() / shortSide)
            longSide > 2200 -> TARGET_MAX_LONG_SIDE.toFloat() / longSide
            else -> 1f
        }
        if (abs(scale - 1f) > 0.05f) {
            val targetW = (current.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (current.height * scale).roundToInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(current, targetW, targetH, true)
            if (ownsCurrent) current.recycle()
            current = resized
            ownsCurrent = true
        }

        // 2. Orientation & Deskewing (only when EXIF rotation or tilt detected)
        val totalRotation = report.rotationDegrees.toFloat() +
            if (OcrQualityIssue.PERSPECTIVE_DISTORTION in report.issues) {
                -report.estimatedSkewDegrees.toFloat()
            } else {
                0f
            }
        if (abs(totalRotation) > 0.5f) {
            val matrix = Matrix().apply { postRotate(totalRotation) }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, matrix, true)
            if (ownsCurrent) current.recycle()
            current = rotated
            ownsCurrent = true
        }

        // 3. Grayscale + contrast enhancement + noise reduction + adaptive thresholding (only when needed)
        if (report.needsContrastOrThreshold) {
            val enhanced = enhanceAndThreshold(current)
            if (ownsCurrent) current.recycle()
            current = enhanced
        }

        return current
    }

    private fun enhanceAndThreshold(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Convert to grayscale luminance
        val luma = IntArray(w * h) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            ((77 * r + 150 * g + 29 * b) shr 8)
        }

        // 3x3 light noise reduction (3x3 median/box blend) + contrast stretch (p2..p98)
        val smoothed = IntArray(w * h)
        val hist = IntArray(256)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val v = if (x in 1 until w - 1 && y in 1 until h - 1) {
                    (
                        luma[row - w + x - 1] + luma[row - w + x] + luma[row - w + x + 1] +
                            luma[row + x - 1] + 2 * luma[row + x] + luma[row + x + 1] +
                            luma[row + w + x - 1] + luma[row + w + x] + luma[row + w + x + 1]
                        ) / 10
                } else {
                    luma[row + x]
                }
                val clamped = v.coerceIn(0, 255)
                smoothed[row + x] = clamped
                hist[clamped]++
            }
        }

        val total = w * h
        var low = 0
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= total * 0.02) {
                low = i
                break
            }
        }
        var high = 255
        acc = 0
        for (i in 255 downTo 0) {
            acc += hist[i]
            if (acc >= total * 0.02) {
                high = i
                break
            }
        }
        val span = (high - low).coerceAtLeast(1)
        for (i in smoothed.indices) {
            smoothed[i] = (((smoothed[i] - low) * 255) / span).coerceIn(0, 255)
        }

        // Bradley-Roth integral-image adaptive thresholding
        val integral = LongArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            val row = y * w
            for (x in 0 until w) {
                rowSum += smoothed[row + x]
                integral[row + x] = rowSum + if (y > 0) integral[row - w + x] else 0L
            }
        }

        val radius = (min(w, h) / 24).coerceIn(8, 28)
        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = (y - radius).coerceAtLeast(0)
            val y2 = (y + radius).coerceAtMost(h - 1)
            val row = y * w
            for (x in 0 until w) {
                val x1 = (x - radius).coerceAtLeast(0)
                val x2 = (x + radius).coerceAtMost(w - 1)
                val count = ((x2 - x1 + 1) * (y2 - y1 + 1)).toLong()
                val sum = integral[y2 * w + x2] -
                    (if (y1 > 0) integral[(y1 - 1) * w + x2] else 0L) -
                    (if (x1 > 0) integral[y2 * w + (x1 - 1)] else 0L) +
                    (if (y1 > 0 && x1 > 0) integral[(y1 - 1) * w + (x1 - 1)] else 0L)

                val localMean = sum / count
                val isDark = smoothed[row + x] * 100L < localMean * 85L
                outPixels[row + x] = if (isDark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }

        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    @Suppress("unused")
    fun toGrayscaleBitmap(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }
}
