package ganesh.gfx.dalal.assistant

import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.view.View
import android.widget.FrameLayout

class OcrVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var launched = false
    private var assistFallbackText: String? = null
    private val fallbackRunnable = Runnable {
        launchOcrActivity(screenshot = null)
    }

    override fun onCreateContentView(): View {
        // Keep session window invisible while waiting for system screenshot callback.
        return FrameLayout(context)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        launched = false
        assistFallbackText = null
        mainHandler.removeCallbacks(fallbackRunnable)
        mainHandler.postDelayed(fallbackRunnable, SCREENSHOT_WAIT_TIMEOUT_MS)
    }

    override fun onHandleAssist(state: AssistState) {
        super.onHandleAssist(state)
        val structure = state.assistStructure ?: return
        val extracted = extractAssistText(structure)
        if (extracted.isNotBlank()) {
            assistFallbackText = extracted
        }
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        mainHandler.removeCallbacks(fallbackRunnable)
        val safeBitmap = if (screenshot != null && screenshot.config == Bitmap.Config.HARDWARE) {
            screenshot.copy(Bitmap.Config.ARGB_8888, false) ?: screenshot
        } else {
            screenshot
        }
        launchOcrActivity(safeBitmap)
    }

    override fun onHide() {
        mainHandler.removeCallbacks(fallbackRunnable)
        super.onHide()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(fallbackRunnable)
        super.onDestroy()
    }

    private fun launchOcrActivity(screenshot: Bitmap?) {
        if (launched) return
        launched = true
        OcrSessionHolder.set(screenshot, assistFallbackText)

        val intent = Intent(context, OcrAssistActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(OcrAssistActivity.EXTRA_FROM_ASSISTANT, true)
        }
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            // Fallback to startAssistantActivity if direct startActivity is restricted.
            runCatching { startAssistantActivity(intent) }
        }
        finish()
    }

    private fun extractAssistText(structure: AssistStructure): String {
        val lines = LinkedHashSet<String>()
        for (i in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
            collectViewText(root, lines)
        }
        return lines.joinToString("\n")
    }

    private fun collectViewText(node: AssistStructure.ViewNode, out: MutableSet<String>) {
        if (node.visibility == View.VISIBLE) {
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        }
        for (i in 0 until node.childCount) {
            collectViewText(node.getChildAt(i), out)
        }
    }

    companion object {
        private const val SCREENSHOT_WAIT_TIMEOUT_MS = 1200L
    }
}
