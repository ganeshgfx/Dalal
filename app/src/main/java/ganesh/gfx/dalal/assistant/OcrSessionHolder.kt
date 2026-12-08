package ganesh.gfx.dalal.assistant

import android.graphics.Bitmap
import java.util.concurrent.atomic.AtomicReference

data class OcrSessionPayload(
    val screenshot: Bitmap?,
    val assistFallbackText: String?
)

/**
 * In-memory handoff for the captured screen Bitmap from [OcrVoiceInteractionSession]
 * to [OcrAssistActivity], avoiding Intent Binder size limits.
 */
object OcrSessionHolder {
    private val pending = AtomicReference<OcrSessionPayload?>(null)

    fun set(screenshot: Bitmap?, assistFallbackText: String?) {
        pending.set(OcrSessionPayload(screenshot, assistFallbackText))
    }

    fun consume(): OcrSessionPayload? = pending.getAndSet(null)
}
