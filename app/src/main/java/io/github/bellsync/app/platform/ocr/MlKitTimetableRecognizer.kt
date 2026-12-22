package io.github.bellsync.app.platform.ocr

import android.content.Context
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

class MlKitTimetableRecognizer(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeFromUri(imageUri: Uri): Result<OcrParseResult> = runCatching {
        val image = InputImage.fromFilePath(context, imageUri)
        val visionText = suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { result -> continuation.resume(result) }
                .addOnFailureListener { error -> continuation.resumeWithException(error) }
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

        TimetableOcrParser.parse(elements)
    }
}
