package ganesh.gfx.dalal.assistant

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Patterns
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrBlock(
    val text: String,
    val boundingBox: Rect?
)

data class OcrResult(
    val fullText: String,
    val blocks: List<OcrBlock>,
    val lines: List<OcrBlock>,
    val imageWidth: Int,
    val imageHeight: Int
)

/**
 * On-device OCR engine backed by bundled ML Kit Text Recognition.
 */
object OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognize(bitmap: Bitmap): OcrResult = suspendCancellableCoroutine { cont ->
        val inputBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else {
            bitmap
        }
        val image = InputImage.fromBitmap(inputBitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (!cont.isActive) return@addOnSuccessListener
                val blocks = visionText.textBlocks.mapNotNull { block ->
                    val trimmed = block.text.trim()
                    if (trimmed.isEmpty()) null
                    else OcrBlock(text = trimmed, boundingBox = block.boundingBox)
                }
                val lines = visionText.textBlocks.flatMap { block ->
                    block.lines.mapNotNull { line ->
                        val trimmed = line.text.trim()
                        if (trimmed.isEmpty()) null
                        else OcrBlock(text = trimmed, boundingBox = line.boundingBox)
                    }
                }
                cont.resume(
                    OcrResult(
                        fullText = visionText.text.trim(),
                        blocks = blocks,
                        lines = lines,
                        imageWidth = inputBitmap.width,
                        imageHeight = inputBitmap.height
                    )
                )
            }
            .addOnFailureListener { error ->
                if (cont.isActive) {
                    cont.resumeWithException(error)
                }
            }
    }

    fun extractUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val matcher = Patterns.WEB_URL.matcher(text)
        val urls = linkedSetOf<String>()
        while (matcher.find()) {
            val raw = matcher.group()?.trim() ?: continue
            val normalized = if (raw.startsWith("http://", ignoreCase = true) ||
                raw.startsWith("https://", ignoreCase = true)
            ) {
                raw
            } else {
                "https://$raw"
            }
            urls.add(normalized)
        }
        return urls.toList()
    }
}
