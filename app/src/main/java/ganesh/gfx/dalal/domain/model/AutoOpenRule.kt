package ganesh.gfx.dalal.domain.model

import android.net.Uri

enum class LinkMatchType {
    DOMAIN,
    DEEPLINK
}

data class AutoOpenRule(
    val pattern: String,
    val matchType: LinkMatchType,
    val packageName: String
) {
    fun matches(uri: Uri): Boolean {
        val cleanPattern = pattern.trim()
        if (cleanPattern.isEmpty()) return false

        return when (matchType) {
            LinkMatchType.DOMAIN -> {
                val host = uri.host?.lowercase() ?: return false
                val target = cleanPattern.lowercase()
                host == target || host.endsWith(".$target")
            }
            LinkMatchType.DEEPLINK -> {
                uri.toString().startsWith(cleanPattern, ignoreCase = true)
            }
        }
    }

    companion object {
        fun findBestMatch(uri: Uri, rules: List<AutoOpenRule>): AutoOpenRule? {
            return rules
                .filter { it.matches(uri) }
                .maxWithOrNull(
                    compareBy<AutoOpenRule> { it.matchType == LinkMatchType.DEEPLINK }
                        .thenBy { it.pattern.length }
                )
        }

        fun suggestDomain(uri: Uri): String? {
            val host = uri.host?.trim()?.lowercase() ?: return null
            return host.removePrefix("www.").ifEmpty { host }
        }
    }
}
