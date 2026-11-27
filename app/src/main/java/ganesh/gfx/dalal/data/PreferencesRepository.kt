package ganesh.gfx.dalal.data

import android.app.UiModeManager
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ganesh.gfx.dalal.domain.model.AutoOpenRule
import ganesh.gfx.dalal.domain.model.LinkMatchType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "dalal_preferences")

class PreferencesRepository(private val context: Context) {

    companion object {
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val ADDITIONAL_APPS_KEY = stringSetPreferencesKey("additional_apps")
        private val EXCLUDED_APPS_KEY = stringSetPreferencesKey("excluded_apps")
        private val AUTO_OPEN_RULES_KEY = stringPreferencesKey("auto_open_rules")
        private val RECENT_LINKS_KEY = stringPreferencesKey("recent_links")
        private const val MAX_RECENT_LINKS = 30
    }

    enum class ThemeMode { SYSTEM, LIGHT, DARK }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        when (prefs[THEME_KEY]) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val additionalApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[ADDITIONAL_APPS_KEY] ?: emptySet()
    }

    val excludedApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[EXCLUDED_APPS_KEY] ?: emptySet()
    }

    val autoOpenRules: Flow<List<AutoOpenRule>> = context.dataStore.data.map { prefs ->
        parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty())
    }

    val recentLinks: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[RECENT_LINKS_KEY]
            ?.lineSequence()
            ?.filter { it.isNotBlank() }
            ?.toList()
            ?: emptyList()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_KEY] = when (mode) {
                ThemeMode.SYSTEM -> "system"
                ThemeMode.LIGHT -> "light"
                ThemeMode.DARK -> "dark"
            }
        }
        val uiModeManager = context.getSystemService(UiModeManager::class.java)
        uiModeManager?.setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }
        )
    }

    suspend fun toggleAdditionalApp(packageName: String) {
        togglePackageInSet(ADDITIONAL_APPS_KEY, packageName)
    }

    suspend fun toggleExcludedApp(packageName: String) {
        togglePackageInSet(EXCLUDED_APPS_KEY, packageName)
    }

    suspend fun saveAutoOpenRule(rule: AutoOpenRule) {
        val cleanPattern = rule.pattern.trim().replace("\t", "").replace("\n", "").replace("\r", "")
        if (cleanPattern.isEmpty()) return
        val normalizedRule = rule.copy(pattern = cleanPattern)

        context.dataStore.edit { prefs ->
            val current = parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty()).toMutableList()
            val index = current.indexOfFirst {
                it.matchType == normalizedRule.matchType &&
                    it.pattern.equals(normalizedRule.pattern, ignoreCase = true)
            }
            if (index >= 0) {
                current[index] = normalizedRule
            } else {
                current.add(0, normalizedRule)
            }
            prefs[AUTO_OPEN_RULES_KEY] = serializeRules(current)
        }
    }

    suspend fun removeAutoOpenRule(rule: AutoOpenRule) {
        context.dataStore.edit { prefs ->
            val updated = parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty()).filterNot {
                it.matchType == rule.matchType &&
                    it.pattern.equals(rule.pattern, ignoreCase = true)
            }
            prefs[AUTO_OPEN_RULES_KEY] = serializeRules(updated)
        }
    }

    suspend fun logLink(url: String) {
        val cleanUrl = url.trim().replace("\n", "").replace("\r", "")
        if (cleanUrl.isEmpty()) return
        val newKey = recentLinkKey(cleanUrl)

        context.dataStore.edit { prefs ->
            val current = prefs[RECENT_LINKS_KEY]
                ?.lineSequence()
                ?.filter { it.isNotBlank() && recentLinkKey(it) != newKey }
                ?.toMutableList()
                ?: mutableListOf()
            current.add(0, cleanUrl)
            prefs[RECENT_LINKS_KEY] = current.take(MAX_RECENT_LINKS).joinToString("\n")
        }
    }

    private fun recentLinkKey(url: String): String {
        val domain = runCatching { android.net.Uri.parse(url) }
            .getOrNull()
            ?.let { AutoOpenRule.suggestDomain(it) }
            .orEmpty()
        return domain.ifEmpty { url }
    }

    suspend fun clearRecentLinks() {
        context.dataStore.edit { prefs ->
            prefs.remove(RECENT_LINKS_KEY)
        }
    }

    private fun parseRules(raw: String): List<AutoOpenRule> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 3) return@mapNotNull null
            val matchType = runCatching { LinkMatchType.valueOf(parts[0]) }.getOrNull()
                ?: return@mapNotNull null
            val pattern = parts[1].trim()
            val pkg = parts[2].trim()
            if (pattern.isEmpty() || pkg.isEmpty()) return@mapNotNull null
            AutoOpenRule(pattern = pattern, matchType = matchType, packageName = pkg)
        }.toList()
    }

    private fun serializeRules(rules: List<AutoOpenRule>): String {
        return rules.joinToString("\n") { "${it.matchType.name}\t${it.pattern}\t${it.packageName}" }
    }

    private suspend fun togglePackageInSet(
        key: Preferences.Key<Set<String>>,
        packageName: String
    ) {
        context.dataStore.edit { prefs ->
            val current = prefs[key] ?: emptySet()
            prefs[key] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }
}
