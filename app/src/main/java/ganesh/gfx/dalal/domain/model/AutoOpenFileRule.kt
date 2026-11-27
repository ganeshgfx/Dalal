package ganesh.gfx.dalal.domain.model

import android.net.Uri
import android.webkit.MimeTypeMap

enum class FileMatchType {
    EXTENSION,
    MIME_TYPE
}

data class RecentFileEntry(
    val extension: String,
    val mimeType: String,
    val displayName: String
) {
    val dedupKey: String
        get() = extension.ifEmpty { mimeType }.ifEmpty { displayName }
}

data class AutoOpenFileRule(
    val pattern: String,
    val matchType: FileMatchType,
    val packageName: String
) {
    fun matches(file: IncomingFile): Boolean {
        return matches(
            extension = suggestExtension(file),
            mimeType = file.mimeType
        )
    }

    fun matches(extension: String?, mimeType: String?): Boolean {
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty()) return false

        return when (matchType) {
            FileMatchType.EXTENSION -> {
                val targetExt = cleanPattern.removePrefix(".").lowercase()
                if (targetExt.isEmpty()) return false
                val fileExt = extension?.trim()?.removePrefix(".")?.lowercase() ?: return false
                fileExt == targetExt
            }
            FileMatchType.MIME_TYPE -> {
                val targetMime = cleanPattern.lowercase()
                val fileMime = mimeType?.trim()?.lowercase() ?: return false
                when {
                    targetMime == "*/*" -> true
                    targetMime.endsWith("/*") -> {
                        val prefix = targetMime.substringBefore('/')
                        prefix.isNotEmpty() && fileMime.substringBefore('/') == prefix
                    }
                    else -> fileMime == targetMime
                }
            }
        }
    }

    companion object {
        fun findBestMatch(file: IncomingFile, rules: List<AutoOpenFileRule>): AutoOpenFileRule? {
            return findBestMatch(
                extension = suggestExtension(file),
                mimeType = file.mimeType,
                rules = rules
            )
        }

        fun findBestMatch(
            extension: String?,
            mimeType: String?,
            rules: List<AutoOpenFileRule>
        ): AutoOpenFileRule? {
            return rules
                .filter { it.matches(extension = extension, mimeType = mimeType) }
                .maxWithOrNull(
                    compareBy<AutoOpenFileRule> { it.matchType == FileMatchType.EXTENSION }
                        .thenBy { !it.pattern.trim().endsWith("/*") && it.pattern.trim() != "*/*" }
                        .thenBy { it.pattern.trim().length }
                )
        }

        fun suggestExtension(file: IncomingFile): String? {
            return extractExtension(file.displayName, file.primaryUri)
        }

        fun extractExtension(displayName: String?, uri: Uri): String? {
            val fromName = displayName
                ?.trim()
                ?.takeIf { '.' in it }
                ?.substringAfterLast('.', "")
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() && !it.contains('/') && !it.contains(' ') }
            if (fromName != null) return fromName

            val fromUrl = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() }
            if (fromUrl != null) return fromUrl

            return uri.lastPathSegment
                ?.takeIf { '.' in it }
                ?.substringAfterLast('.', "")
                ?.lowercase()
                ?.takeIf { it.isNotEmpty() && !it.contains('/') && !it.contains(' ') }
        }
    }
}
