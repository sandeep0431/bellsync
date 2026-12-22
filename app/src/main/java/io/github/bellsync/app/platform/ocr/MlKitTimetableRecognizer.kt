package io.github.bellsync.app.platform.ocr

import android.content.Context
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

data class OcrRecognitionOutput(
    val parseResult: OcrParseResult,
    val qualityReport: OcrQualityReport?
)

class MlKitTimetableRecognizer(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun analyzeQualityFromUri(imageUri: Uri): OcrQualityReport? = runCatching {
        val rotation = OcrQualityAnalyzer.readExifRotationDegrees(context, imageUri)
        val bitmap = context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return@runCatching null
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
        val originalBitmap = context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }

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
}
