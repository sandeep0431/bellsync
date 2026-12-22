package io.github.bellsync.app.platform.ocr

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class OcrQualityIssue {
    LOW_RESOLUTION,
    EXCESSIVE_BLUR,
    INCORRECT_ORIENTATION,
    LOW_CONTRAST,
    EXTREME_BRIGHTNESS,
    PERSPECTIVE_DISTORTION
}

data class OcrQualityReport(
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val blurVariance: Double,
    val contrastSpread: Int,
    val meanBrightness: Int,
    val estimatedSkewDegrees: Double,
    val issues: List<OcrQualityIssue>,
    val warnings: List<String>
) {
    val needsDeskew: Boolean
        get() = OcrQualityIssue.INCORRECT_ORIENTATION in issues ||
            OcrQualityIssue.PERSPECTIVE_DISTORTION in issues

    val needsContrastOrThreshold: Boolean
        get() = OcrQualityIssue.LOW_CONTRAST in issues ||
            OcrQualityIssue.EXTREME_BRIGHTNESS in issues

    val needsResize: Boolean
        get() = OcrQualityIssue.LOW_RESOLUTION in issues || max(width, height) > 2200
}

object OcrQualityAnalyzer {

    private const val ANALYSIS_MAX_DIM = 360

    fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        }.getOrDefault(0)
    }

    fun analyze(bitmap: Bitmap, rotationDegrees: Int = 0): OcrQualityReport {
        val origW = bitmap.width
        val origH = bitmap.height
        val scale = min(1f, ANALYSIS_MAX_DIM.toFloat() / max(origW, origH).coerceAtLeast(1))
        val w = (origW * scale).roundToInt().coerceAtLeast(1)
        val h = (origH * scale).roundToInt().coerceAtLeast(1)
        val sampled = if (w == origW && h == origH) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        }

        val pixels = IntArray(w * h)
        sampled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (sampled !== bitmap) sampled.recycle()

        val luma = IntArray(w * h) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            ((77 * r + 150 * g + 29 * b) shr 8)
        }

        return analyzeLumaGrid(
            luma = luma,
            width = w,
            height = h,
            originalWidth = origW,
            originalHeight = origH,
            rotationDegrees = rotationDegrees
        )
    }

    fun analyzeLumaGrid(
        luma: IntArray,
        width: Int,
        height: Int,
        originalWidth: Int,
        originalHeight: Int,
        rotationDegrees: Int = 0
    ): OcrQualityReport {
        val issues = mutableListOf<OcrQualityIssue>()
        val warnings = mutableListOf<String>()

        // 1. Resolution check
        val minDim = min(originalWidth, originalHeight)
        if (minDim < 600) {
            issues += OcrQualityIssue.LOW_RESOLUTION
            warnings += "Low resolution (${originalWidth}x${originalHeight}); small text may be misread."
        }

        // 2. Orientation check
        if (rotationDegrees != 0) {
            issues += OcrQualityIssue.INCORRECT_ORIENTATION
            warnings += "Image is rotated (${rotationDegrees}°); auto-rotating before OCR."
        }

        // 3. Brightness & Contrast via luminance histogram (5th–95th percentile spread)
        val hist = IntArray(256)
        var sumLuma = 0L
        for (v in luma) {
            val clamped = v.coerceIn(0, 255)
            hist[clamped]++
            sumLuma += clamped
        }
        val total = luma.size.coerceAtLeast(1)
        val meanBrightness = (sumLuma / total).toInt()
        val p5 = percentile(hist, total, 0.05)
        val p95 = percentile(hist, total, 0.95)
        val contrastSpread = p95 - p5

        if (contrastSpread < 55) {
            issues += OcrQualityIssue.LOW_CONTRAST
            warnings += "Low contrast detected; enhancing contrast before OCR."
        }
        if (meanBrightness < 55 || meanBrightness > 235) {
            issues += OcrQualityIssue.EXTREME_BRIGHTNESS
            warnings += if (meanBrightness < 55) {
                "Image is very dark; applying adaptive enhancement."
            } else {
                "Image is overexposed; applying adaptive enhancement."
            }
        }

        // 4. Blur detection via Laplacian variance
        val blurVariance = computeLaplacianVariance(luma, width, height)
        if (blurVariance < 45.0) {
            issues += OcrQualityIssue.EXCESSIVE_BLUR
            warnings += "Image appears blurry; retake a sharper photo if text is missed."
        }

        // 5. Tilt / perspective distortion estimation from dominant gradient orientation
        val estimatedSkew = estimateDominantSkewDegrees(luma, width, height)
        if (abs(estimatedSkew) > 2.5) {
            issues += OcrQualityIssue.PERSPECTIVE_DISTORTION
            warnings += "Tilted or skewed layout (~${estimatedSkew.roundToInt()}°); applying deskew."
        }

        return OcrQualityReport(
            width = originalWidth,
            height = originalHeight,
            rotationDegrees = rotationDegrees,
            blurVariance = blurVariance,
            contrastSpread = contrastSpread,
            meanBrightness = meanBrightness,
            estimatedSkewDegrees = estimatedSkew,
            issues = issues,
            warnings = warnings
        )
    }

    private fun percentile(hist: IntArray, total: Int, fraction: Double): Int {
        val target = (total * fraction).toInt()
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 255
    }

    private fun computeLaplacianVariance(luma: IntArray, w: Int, h: Int): Double {
        if (w < 3 || h < 3) return 0.0
        var count = 0
        var sum = 0.0
        var sumSq = 0.0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val lap = (
                    luma[row - w + x] +
                        luma[row + w + x] +
                        luma[row + x - 1] +
                        luma[row + x + 1] -
                        4 * luma[row + x]
                    ).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }

    private fun estimateDominantSkewDegrees(luma: IntArray, w: Int, h: Int): Double {
        if (w < 5 || h < 5) return 0.0
        // Histogram of small-angle deviations (-15..+15 deg) around horizontal edges
        val bins = DoubleArray(31) // index 0 -> -15 deg, index 15 -> 0 deg, index 30 -> +15 deg
        for (y in 1 until h - 1 step 2) {
            val row = y * w
            for (x in 1 until w - 1 step 2) {
                val gx = (luma[row + x + 1] - luma[row + x - 1]).toDouble()
                val gy = (luma[row + w + x] - luma[row - w + x]).toDouble()
                val mag = abs(gx) + abs(gy)
                if (mag > 40.0 && abs(gy) > abs(gx) * 2.0) {
                    // Horizontal-ish edge: normal is (gx, gy), tangent angle = atan2(gx, gy)
                    val angleDeg = Math.toDegrees(atan2(gx, gy))
                    if (abs(angleDeg) <= 15.0) {
                        val bin = (angleDeg + 15.0).roundToInt().coerceIn(0, 30)
                        bins[bin] += mag
                    }
                }
            }
        }
        var bestBin = 15
        var bestWeight = 0.0
        for (i in bins.indices) {
            if (bins[i] > bestWeight) {
                bestWeight = bins[i]
                bestBin = i
            }
        }
        return if (bestWeight <= 0.0) 0.0 else (bestBin - 15).toDouble()
    }
}
