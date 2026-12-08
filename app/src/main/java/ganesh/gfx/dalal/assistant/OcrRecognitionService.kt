package ganesh.gfx.dalal.assistant

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionService

/**
 * Minimal RecognitionService required by Android's VoiceInteractionServiceInfo parser
 * so the app can register as a system Digital Assistant.
 */
class OcrRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) = Unit
    override fun onCancel(listener: Callback?) = Unit
    override fun onStopListening(listener: Callback?) = Unit
    override fun onCheckRecognitionSupport(
        recognizerIntent: Intent,
        supportCallback: SupportCallback
    ) = Unit
}
