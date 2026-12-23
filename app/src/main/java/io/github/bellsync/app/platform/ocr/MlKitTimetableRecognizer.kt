package io.github.bellsync.app.platform.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.bellsync.app.domain.ocr.OcrBoundingBox
import io.github.bellsync.app.domain.ocr.OcrParseResult
import io.github.bellsync.app.domain.ocr.OcrTextElement
import io.github.bellsync.app.domain.ocr.TimetableOcrParser
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

data class OcrRecognitionOutput(
    val parseResult: OcrParseResult,
    val qualityReport: OcrQualityReport?
)

class MlKitTimetableRecognizer(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private fun decodeBoundedBitmap(imageUri: Uri, maxDimension: Int = MAX_DECODE_DIMENSION): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val rawW = boundsOptions.outWidth
        val rawH = boundsOptions.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (max(rawW / sampleSize, rawH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    fun analyzeQualityFromUri(imageUri: Uri): OcrQualityReport? = runCatching {
        val rotation = OcrQualityAnalyzer.readExifRotationDegrees(context, imageUri)
        val bitmap = decodeBoundedBitmap(imageUri) ?: return@runCatching null
        try {
            OcrQualityAnalyzer.analyze(bitmap, rotation)
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()

    suspend fun recognizeFromUri(
        imageUri: Uri,
        knownSubjects: List<String> = emptyList()
    ): Result<OcrRecognitionOutput> = runCatching {
        val rotation = OcrQualityAnalyzer.readExifRotationDegrees(context, imageUri)
        val originalBitmap = decodeBoundedBitmap(imageUri)

        val qualityReport = originalBitmap?.let { OcrQualityAnalyzer.analyze(it, rotation) }
        val processedBitmap = if (originalBitmap != null && qualityReport != null) {
            OcrImagePreprocessor.preprocessIfNeeded(originalBitmap, qualityReport)
        } else {
            null
        }

        val inputImage = if (processedBitmap != null) {
            InputImage.fromBitmap(processedBitmap, 0)
        } else {
            InputImage.fromFilePath(context, imageUri)
        }

        val visionText = try {
            suspendCancellableCoroutine { continuation ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { result -> continuation.resume(result) }
                    .addOnFailureListener { error -> continuation.resumeWithException(error) }
            }
        } finally {
            if (processedBitmap != null && processedBitmap !== originalBitmap) {
                processedBitmap.recycle()
            }
            originalBitmap?.recycle()
        }

        val elements = visionText.textBlocks.flatMap { block ->
            if (block.lines.isEmpty()) {
                listOf(
                    OcrTextElement(
                        text = block.text,
                        boundingBox = block.boundingBox?.let {
                            OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                        }
                    )
                )
            } else {
                block.lines.map { line ->
                    OcrTextElement(
                        text = line.text,
                        boundingBox = line.boundingBox?.let {
                            OcrBoundingBox(it.left, it.top, it.right, it.bottom)
                        }
                    )
                }
            }
        }

        OcrRecognitionOutput(
            parseResult = TimetableOcrParser.parse(elements, knownSubjects),
            qualityReport = qualityReport
        )
    }

    companion object {
        private const val MAX_DECODE_DIMENSION = 2560
    }
}
