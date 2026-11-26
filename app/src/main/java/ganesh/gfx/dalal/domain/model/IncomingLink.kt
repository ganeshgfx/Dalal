package ganesh.gfx.dalal.domain.model

import android.content.Intent
import android.net.Uri

/**
 * Encapsulates an incoming link with all metadata needed for dispatch.
 */
data class IncomingLink(
    val originalAction: String,
    val uri: Uri,
    val mimeType: String?,
    val categories: Set<String>,
    val sourcePackage: String?
) {
    companion object {
        /**
         * Extract an IncomingLink from an ACTION_VIEW intent.
         */
        fun fromViewIntent(intent: Intent): IncomingLink? {
            val uri = intent.data ?: return null
            return IncomingLink(
                originalAction = intent.action ?: Intent.ACTION_VIEW,
                uri = uri,
                mimeType = intent.type,
                categories = intent.categories.orEmpty(),
                sourcePackage = intent.`package`
            )
        }

        /**
         * Extract an IncomingLink from an ACTION_SEND intent.
         * Attempts to find a URL in EXTRA_TEXT.
         */
        fun fromSendIntent(intent: Intent): IncomingLink? {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            val uri = extractUri(text) ?: intent.clipData?.let { clip ->
                (0 until clip.itemCount).firstNotNullOfOrNull { i ->
                    clip.getItemAt(i)?.uri ?: extractUri(clip.getItemAt(i)?.text?.toString())
                }
            } ?: return null

            return IncomingLink(
                originalAction = Intent.ACTION_SEND,
                uri = uri,
                mimeType = intent.type,
                categories = intent.categories.orEmpty(),
                sourcePackage = intent.`package`
            )
        }

        private fun extractUri(text: String?): Uri? {
            if (text.isNullOrBlank()) return null
            // Find URL pattern in text
            val urlPattern = Regex("(https?://[^\\s]+|[a-zA-Z][a-zA-Z0-9+.-]*://[^\\s]+)")
            val match = urlPattern.find(text) ?: return null
            return try {
                Uri.parse(match.value)
            } catch (_: Exception) {
                null
            }
        }
    }
}
