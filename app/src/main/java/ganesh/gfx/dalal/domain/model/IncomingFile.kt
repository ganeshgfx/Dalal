package ganesh.gfx.dalal.domain.model

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap

enum class OpenWithMode {
    OPEN,
    SHARE
}

/**
 * Encapsulates an incoming file (single or multiple URIs) for the Open With / Share sheet.
 */
data class IncomingFile(
    val originalAction: String,
    val uris: List<Uri>,
    val mimeType: String?,
    val displayName: String?,
    val extraText: String? = null,
    val extraSubject: String? = null
) {
    val primaryUri: Uri get() = uris.first()
    val isMultiple: Boolean get() = uris.size > 1

    companion object {
        fun fromIntent(intent: Intent, contentResolver: ContentResolver): IncomingFile? {
            val action = intent.action ?: return null
            val uris = extractUris(intent, action)
            if (uris.isEmpty()) return null

            val primaryUri = uris.first()
            val displayName = resolveDisplayName(contentResolver, primaryUri)
            val mimeType = resolveMimeType(
                intentType = intent.type,
                uri = primaryUri,
                displayName = displayName,
                contentResolver = contentResolver
            )

            return IncomingFile(
                originalAction = action,
                uris = uris,
                mimeType = mimeType,
                displayName = displayName,
                extraText = intent.getStringExtra(Intent.EXTRA_TEXT),
                extraSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            )
        }

        private fun extractUris(intent: Intent, action: String): List<Uri> {
            val result = LinkedHashSet<Uri>()
            when (action) {
                Intent.ACTION_VIEW -> {
                    intent.data?.let { result.add(it) }
                }
                Intent.ACTION_SEND -> {
                    getParcelableUri(intent, Intent.EXTRA_STREAM)?.let { result.add(it) }
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    getParcelableUriList(intent, Intent.EXTRA_STREAM).forEach { result.add(it) }
                }
            }
            if (result.isEmpty()) {
                intent.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i)?.uri?.let { result.add(it) }
                    }
                }
            }
            return result.toList()
        }

        @Suppress("DEPRECATION")
        private fun getParcelableUri(intent: Intent, key: String): Uri? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(key, Uri::class.java)
            } else {
                intent.getParcelableExtra(key)
            }
        }

        @Suppress("DEPRECATION")
        private fun getParcelableUriList(intent: Intent, key: String): List<Uri> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
            } else {
                intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
            }
        }

        private fun resolveDisplayName(contentResolver: ContentResolver, uri: Uri): String? {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                try {
                    contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) {
                                val name = cursor.getString(idx)
                                if (!name.isNullOrBlank()) return name
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Fall back to path segment
                }
            }
            return uri.lastPathSegment?.takeIf { it.isNotBlank() }
        }

        private fun resolveMimeType(
            intentType: String?,
            uri: Uri,
            displayName: String?,
            contentResolver: ContentResolver
        ): String {
            val isGeneric = intentType.isNullOrBlank() ||
                intentType == "*/*" ||
                intentType == "application/octet-stream"

            if (!isGeneric) return intentType!!

            val resolvedFromProvider = try {
                contentResolver.getType(uri)
            } catch (_: Exception) {
                null
            }
            if (!resolvedFromProvider.isNullOrBlank() &&
                resolvedFromProvider != "*/*" &&
                resolvedFromProvider != "application/octet-stream"
            ) {
                return resolvedFromProvider
            }

            val extSource = displayName ?: uri.toString()
            val ext = MimeTypeMap.getFileExtensionFromUrl(extSource)
                .ifBlank { extSource.substringAfterLast('.', "") }
                .lowercase()
            if (ext.isNotBlank()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            }

            return intentType?.takeIf { it.isNotBlank() } ?: "*/*"
        }
    }
}
