package ganesh.gfx.dalal.data

import android.app.UiModeManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ganesh.gfx.dalal.domain.model.AutoOpenFileRule
import ganesh.gfx.dalal.domain.model.AutoOpenRule
import ganesh.gfx.dalal.domain.model.FileMatchType
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.domain.model.LinkMatchType
import ganesh.gfx.dalal.domain.model.RecentFileEntry
import ganesh.gfx.dalal.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "dalal_preferences")

class PreferencesRepository(private val context: Context) {

    @Volatile
    private var shizukuManager: ShizukuManager? = null

    fun attachShizuku(manager: ShizukuManager) {
        shizukuManager = manager
    }

    companion object {
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val ADDITIONAL_APPS_KEY = stringSetPreferencesKey("additional_apps")
        private val PINNED_APPS_KEY = stringSetPreferencesKey("pinned_apps")
        private val HOME_PINNED_APPS_KEY = stringSetPreferencesKey("home_pinned_apps")
        private val EXCLUDED_APPS_KEY = stringSetPreferencesKey("excluded_apps")
        private val DISABLE_APPS_KEY = stringSetPreferencesKey("disable_apps")
        private val AUTO_OPEN_RULES_KEY = stringPreferencesKey("auto_open_rules")
        private val AUTO_OPEN_FILE_RULES_KEY = stringPreferencesKey("auto_open_file_rules")
        private val RECENT_LINKS_KEY = stringPreferencesKey("recent_links")
        private val RECENT_FILES_KEY = stringPreferencesKey("recent_files")
        private val SHIZUKU_FORK_INTEGRATION_KEY = booleanPreferencesKey("shizuku_fork_integration")
        private val SHIZUKU_AUTH_TOKEN_KEY = stringPreferencesKey("shizuku_auth_token")
        private val SHIZUKU_PACKAGE_KEY = stringPreferencesKey("shizuku_package")
        private val SHIZUKU_START_ACTION_KEY = stringPreferencesKey("shizuku_start_action")
        private val SHIZUKU_STOP_ACTION_KEY = stringPreferencesKey("shizuku_stop_action")
        private val SHIZUKU_AUTO_START_KEY = booleanPreferencesKey("shizuku_auto_start")
        private val SHIZUKU_AUTO_STOP_KEY = booleanPreferencesKey("shizuku_auto_stop")
        private val AUTO_DISABLE_ON_LOCK_KEY = booleanPreferencesKey("auto_disable_on_lock")
        private val AUTO_DISABLE_DELAY_MINUTES_KEY = intPreferencesKey("auto_disable_delay_minutes")
        private val WIDGET_APPS_KEY = stringSetPreferencesKey("widget_apps")
        private val AUTO_RESTORE_DONE_KEY = booleanPreferencesKey("auto_restore_done")
        private val HOME_HINT_DISMISSED_KEY = booleanPreferencesKey("home_hint_dismissed")
        private val autoRestoreMutex = Mutex()
        const val DEFAULT_AUTO_DISABLE_DELAY_MINUTES = 1
        private const val MAX_RECENT_LINKS = 30
        private const val MAX_RECENT_FILES = 30
        const val BACKUP_FILE_NAME = "dalal_settings.json"
        private const val BACKUP_RELATIVE_PATH = "Documents/Dalal"

        private val backupDiskPath: String by lazy {
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                "Dalal/$BACKUP_FILE_NAME"
            ).absolutePath
        }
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

    val pinnedApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[PINNED_APPS_KEY] ?: emptySet()
    }

    val homePinnedApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[HOME_PINNED_APPS_KEY] ?: emptySet()
    }

    val excludedApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[EXCLUDED_APPS_KEY] ?: emptySet()
    }

    val appsToDisable: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[DISABLE_APPS_KEY] ?: emptySet()
    }

    val autoOpenRules: Flow<List<AutoOpenRule>> = context.dataStore.data.map { prefs ->
        parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty())
    }

    val autoOpenFileRules: Flow<List<AutoOpenFileRule>> = context.dataStore.data.map { prefs ->
        parseFileRules(prefs[AUTO_OPEN_FILE_RULES_KEY].orEmpty())
    }

    val recentLinks: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[RECENT_LINKS_KEY]
            ?.lineSequence()
            ?.filter { it.isNotBlank() }
            ?.toList()
            ?: emptyList()
    }

    val recentFiles: Flow<List<RecentFileEntry>> = context.dataStore.data.map { prefs ->
        parseRecentFiles(prefs[RECENT_FILES_KEY].orEmpty())
    }

    val shizukuForkIntegration: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_FORK_INTEGRATION_KEY] ?: false
    }

    val shizukuAuthToken: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_AUTH_TOKEN_KEY].orEmpty()
    }

    val shizukuPackage: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_PACKAGE_KEY].orEmpty()
    }

    val shizukuStartAction: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_START_ACTION_KEY].orEmpty()
    }

    val shizukuStopAction: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_STOP_ACTION_KEY].orEmpty()
    }

    val shizukuAutoStart: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_AUTO_START_KEY] ?: false
    }

    val shizukuAutoStop: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[SHIZUKU_AUTO_STOP_KEY] ?: false
    }

    val autoDisableOnLock: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[AUTO_DISABLE_ON_LOCK_KEY] ?: false
    }

    val autoDisableDelayMinutes: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[AUTO_DISABLE_DELAY_MINUTES_KEY] ?: DEFAULT_AUTO_DISABLE_DELAY_MINUTES).coerceAtLeast(1)
    }

    val widgetApps: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[WIDGET_APPS_KEY] ?: emptySet()
    }

    val homeHintDismissed: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[HOME_HINT_DISMISSED_KEY] ?: false
    }

    suspend fun setShizukuForkIntegration(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_FORK_INTEGRATION_KEY] = enabled
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuAuthToken(token: String) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_AUTH_TOKEN_KEY] = token.trim()
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuPackage(packageName: String) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_PACKAGE_KEY] = packageName.trim()
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuStartAction(action: String) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_START_ACTION_KEY] = action.trim()
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuStopAction(action: String) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_STOP_ACTION_KEY] = action.trim()
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuAutoStart(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_AUTO_START_KEY] = enabled
        }
        syncBackupToDocuments()
    }

    suspend fun setShizukuAutoStop(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SHIZUKU_AUTO_STOP_KEY] = enabled
        }
        syncBackupToDocuments()
    }

    suspend fun setAutoDisableOnLock(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_DISABLE_ON_LOCK_KEY] = enabled
        }
        syncBackupToDocuments()
    }

    suspend fun setAutoDisableDelayMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_DISABLE_DELAY_MINUTES_KEY] = minutes.coerceIn(1, 1440)
        }
        syncBackupToDocuments()
    }

    suspend fun dismissHomeHint() {
        context.dataStore.edit { prefs ->
            prefs[HOME_HINT_DISMISSED_KEY] = true
        }
    }

    suspend fun addWidgetApp(packageName: String) {
        if (packageName.isBlank()) return
        var changed = false
        context.dataStore.edit { prefs ->
            val current = prefs[WIDGET_APPS_KEY] ?: emptySet()
            if (packageName !in current) {
                prefs[WIDGET_APPS_KEY] = current + packageName
                changed = true
            }
        }
        if (changed) {
            syncBackupToDocuments()
        }
    }

    suspend fun removeWidgetApp(packageName: String) {
        var changed = false
        context.dataStore.edit { prefs ->
            val current = prefs[WIDGET_APPS_KEY] ?: emptySet()
            if (packageName in current) {
                prefs[WIDGET_APPS_KEY] = current - packageName
                changed = true
            }
        }
        if (changed) {
            syncBackupToDocuments()
        }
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
        syncBackupToDocuments()
    }

    suspend fun toggleAdditionalApp(packageName: String) {
        togglePackageInSet(ADDITIONAL_APPS_KEY, packageName)
        syncBackupToDocuments()
    }

    suspend fun togglePinnedApp(packageName: String) {
        togglePackageInSet(PINNED_APPS_KEY, packageName)
        syncBackupToDocuments()
    }

    suspend fun toggleHomePinnedApp(packageName: String) {
        togglePackageInSet(HOME_PINNED_APPS_KEY, packageName)
        syncBackupToDocuments()
    }

    suspend fun toggleExcludedApp(packageName: String) {
        togglePackageInSet(EXCLUDED_APPS_KEY, packageName)
        syncBackupToDocuments()
    }

    suspend fun toggleAppToDisable(packageName: String) {
        togglePackageInSet(DISABLE_APPS_KEY, packageName)
        syncBackupToDocuments()
    }

    suspend fun addAppsToDisable(packageNames: Set<String>) {
        if (packageNames.isEmpty()) return
        var changed = false
        context.dataStore.edit { prefs ->
            val current = prefs[DISABLE_APPS_KEY] ?: emptySet()
            val updated = current + packageNames
            if (updated != current) {
                prefs[DISABLE_APPS_KEY] = updated
                changed = true
            }
        }
        if (changed) {
            syncBackupToDocuments()
        }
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
        syncBackupToDocuments()
    }

    suspend fun removeAutoOpenRule(rule: AutoOpenRule) {
        context.dataStore.edit { prefs ->
            val updated = parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty()).filterNot {
                it.matchType == rule.matchType &&
                    it.pattern.equals(rule.pattern, ignoreCase = true)
            }
            prefs[AUTO_OPEN_RULES_KEY] = serializeRules(updated)
        }
        syncBackupToDocuments()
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
        syncBackupToDocuments()
    }

    private fun recentLinkKey(url: String): String {
        val domain = runCatching { Uri.parse(url) }
            .getOrNull()
            ?.let { AutoOpenRule.suggestDomain(it) }
            .orEmpty()
        return domain.ifEmpty { url }
    }

    suspend fun clearRecentLinks() {
        context.dataStore.edit { prefs ->
            prefs.remove(RECENT_LINKS_KEY)
        }
        syncBackupToDocuments()
    }

    suspend fun saveAutoOpenFileRule(rule: AutoOpenFileRule) {
        val rawPattern = rule.pattern.trim().replace("\t", "").replace("\n", "").replace("\r", "")
        val cleanPattern = when (rule.matchType) {
            FileMatchType.EXTENSION -> rawPattern.removePrefix(".").lowercase()
            FileMatchType.MIME_TYPE -> rawPattern.lowercase()
        }
        if (cleanPattern.isEmpty()) return
        val normalizedRule = rule.copy(pattern = cleanPattern)

        context.dataStore.edit { prefs ->
            val current = parseFileRules(prefs[AUTO_OPEN_FILE_RULES_KEY].orEmpty()).toMutableList()
            val index = current.indexOfFirst {
                it.matchType == normalizedRule.matchType &&
                    it.pattern.equals(normalizedRule.pattern, ignoreCase = true)
            }
            if (index >= 0) {
                current[index] = normalizedRule
            } else {
                current.add(0, normalizedRule)
            }
            prefs[AUTO_OPEN_FILE_RULES_KEY] = serializeFileRules(current)
        }
        syncBackupToDocuments()
    }

    suspend fun removeAutoOpenFileRule(rule: AutoOpenFileRule) {
        context.dataStore.edit { prefs ->
            val updated = parseFileRules(prefs[AUTO_OPEN_FILE_RULES_KEY].orEmpty()).filterNot {
                it.matchType == rule.matchType &&
                    it.pattern.equals(rule.pattern, ignoreCase = true)
            }
            prefs[AUTO_OPEN_FILE_RULES_KEY] = serializeFileRules(updated)
        }
        syncBackupToDocuments()
    }

    suspend fun logFile(file: IncomingFile) {
        val ext = AutoOpenFileRule.suggestExtension(file).orEmpty()
            .replace("\t", "").replace("\n", "").replace("\r", "")
        val mime = file.mimeType.orEmpty().trim()
            .replace("\t", "").replace("\n", "").replace("\r", "")
        val name = file.displayName.orEmpty().trim()
            .replace("\t", "").replace("\n", "").replace("\r", "")
        val entry = RecentFileEntry(extension = ext, mimeType = mime, displayName = name)
        if (entry.dedupKey.isEmpty()) return

        context.dataStore.edit { prefs ->
            val current = parseRecentFiles(prefs[RECENT_FILES_KEY].orEmpty())
                .filterNot { it.dedupKey.equals(entry.dedupKey, ignoreCase = true) }
                .toMutableList()
            current.add(0, entry)
            prefs[RECENT_FILES_KEY] = serializeRecentFiles(current.take(MAX_RECENT_FILES))
        }
        syncBackupToDocuments()
    }

    suspend fun clearRecentFiles() {
        context.dataStore.edit { prefs ->
            prefs.remove(RECENT_FILES_KEY)
        }
        syncBackupToDocuments()
    }

    private fun parseFileRules(raw: String): List<AutoOpenFileRule> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 3) return@mapNotNull null
            val matchType = runCatching { FileMatchType.valueOf(parts[0]) }.getOrNull()
                ?: return@mapNotNull null
            val pattern = parts[1].trim()
            val pkg = parts[2].trim()
            if (pattern.isEmpty() || pkg.isEmpty()) return@mapNotNull null
            AutoOpenFileRule(pattern = pattern, matchType = matchType, packageName = pkg)
        }.toList()
    }

    private fun serializeFileRules(rules: List<AutoOpenFileRule>): String {
        return rules.joinToString("\n") { "${it.matchType.name}\t${it.pattern}\t${it.packageName}" }
    }

    private fun parseRecentFiles(raw: String): List<RecentFileEntry> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 3) return@mapNotNull null
            val entry = RecentFileEntry(
                extension = parts[0].trim(),
                mimeType = parts[1].trim(),
                displayName = parts[2].trim()
            )
            if (entry.dedupKey.isEmpty()) null else entry
        }.toList()
    }

    private fun serializeRecentFiles(entries: List<RecentFileEntry>): String {
        return entries.joinToString("\n") { "${it.extension}\t${it.mimeType}\t${it.displayName}" }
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

    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val root = JSONObject()
        root.put("version", 1)
        root.put("themeMode", prefs[THEME_KEY] ?: "system")
        root.put("additionalApps", JSONArray((prefs[ADDITIONAL_APPS_KEY] ?: emptySet()).sorted()))
        root.put("pinnedApps", JSONArray((prefs[PINNED_APPS_KEY] ?: emptySet()).sorted()))
        root.put("excludedApps", JSONArray((prefs[EXCLUDED_APPS_KEY] ?: emptySet()).sorted()))
        root.put("disableApps", JSONArray((prefs[DISABLE_APPS_KEY] ?: emptySet()).sorted()))

        val rulesArray = JSONArray()
        parseRules(prefs[AUTO_OPEN_RULES_KEY].orEmpty()).forEach { rule ->
            rulesArray.put(
                JSONObject().apply {
                    put("matchType", rule.matchType.name)
                    put("pattern", rule.pattern)
                    put("packageName", rule.packageName)
                }
            )
        }
        root.put("autoOpenRules", rulesArray)

        val fileRulesArray = JSONArray()
        parseFileRules(prefs[AUTO_OPEN_FILE_RULES_KEY].orEmpty()).forEach { rule ->
            fileRulesArray.put(
                JSONObject().apply {
                    put("matchType", rule.matchType.name)
                    put("pattern", rule.pattern)
                    put("packageName", rule.packageName)
                }
            )
        }
        root.put("autoOpenFileRules", fileRulesArray)

        val linksArray = JSONArray()
        prefs[RECENT_LINKS_KEY]
            ?.lineSequence()
            ?.filter { it.isNotBlank() }
            ?.forEach { linksArray.put(it) }
        root.put("recentLinks", linksArray)

        val filesArray = JSONArray()
        parseRecentFiles(prefs[RECENT_FILES_KEY].orEmpty()).forEach { entry ->
            filesArray.put(
                JSONObject().apply {
                    put("extension", entry.extension)
                    put("mimeType", entry.mimeType)
                    put("displayName", entry.displayName)
                }
            )
        }
        root.put("recentFiles", filesArray)
        root.put("shizukuForkIntegration", prefs[SHIZUKU_FORK_INTEGRATION_KEY] ?: false)
        root.put("shizukuAuthToken", prefs[SHIZUKU_AUTH_TOKEN_KEY].orEmpty())
        root.put("shizukuPackage", prefs[SHIZUKU_PACKAGE_KEY].orEmpty())
        root.put("shizukuStartAction", prefs[SHIZUKU_START_ACTION_KEY].orEmpty())
        root.put("shizukuStopAction", prefs[SHIZUKU_STOP_ACTION_KEY].orEmpty())
        root.put("shizukuAutoStart", prefs[SHIZUKU_AUTO_START_KEY] ?: false)
        root.put("shizukuAutoStop", prefs[SHIZUKU_AUTO_STOP_KEY] ?: false)
        root.put("autoDisableOnLock", prefs[AUTO_DISABLE_ON_LOCK_KEY] ?: false)
        root.put(
            "autoDisableDelayMinutes",
            (prefs[AUTO_DISABLE_DELAY_MINUTES_KEY] ?: DEFAULT_AUTO_DISABLE_DELAY_MINUTES).coerceAtLeast(1)
        )
        root.put("widgetApps", JSONArray((prefs[WIDGET_APPS_KEY] ?: emptySet()).sorted()))

        root.toString(2)
    }

    suspend fun importFromJson(rawJson: String): Boolean = withContext(Dispatchers.IO) {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return@withContext false

        val themeStr = root.optString("themeMode", "system")
        val theme = when (themeStr) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }

        val additional = parseJsonStringSet(root.optJSONArray("additionalApps"))
        val pinned = parseJsonStringSet(root.optJSONArray("pinnedApps"))
        val excluded = parseJsonStringSet(root.optJSONArray("excludedApps"))
        val disableApps = parseJsonStringSet(root.optJSONArray("disableApps"))

        val rules = mutableListOf<AutoOpenRule>()
        val rulesArray = root.optJSONArray("autoOpenRules")
        if (rulesArray != null) {
            for (i in 0 until rulesArray.length()) {
                val obj = rulesArray.optJSONObject(i) ?: continue
                val matchType = runCatching {
                    LinkMatchType.valueOf(obj.optString("matchType"))
                }.getOrNull() ?: continue
                val pattern = obj.optString("pattern").trim()
                val pkg = obj.optString("packageName").trim()
                if (pattern.isNotEmpty() && pkg.isNotEmpty()) {
                    rules.add(AutoOpenRule(pattern = pattern, matchType = matchType, packageName = pkg))
                }
            }
        }

        val links = mutableListOf<String>()
        val linksArray = root.optJSONArray("recentLinks")
        if (linksArray != null) {
            for (i in 0 until linksArray.length()) {
                val url = linksArray.optString(i).trim()
                if (url.isNotEmpty()) links.add(url)
            }
        }

        val fileRules = mutableListOf<AutoOpenFileRule>()
        val fileRulesArray = root.optJSONArray("autoOpenFileRules")
        if (fileRulesArray != null) {
            for (i in 0 until fileRulesArray.length()) {
                val obj = fileRulesArray.optJSONObject(i) ?: continue
                val matchType = runCatching {
                    FileMatchType.valueOf(obj.optString("matchType"))
                }.getOrNull() ?: continue
                val pattern = obj.optString("pattern").trim()
                val pkg = obj.optString("packageName").trim()
                if (pattern.isNotEmpty() && pkg.isNotEmpty()) {
                    fileRules.add(AutoOpenFileRule(pattern = pattern, matchType = matchType, packageName = pkg))
                }
            }
        }

        val recentFileEntries = mutableListOf<RecentFileEntry>()
        val filesArray = root.optJSONArray("recentFiles")
        if (filesArray != null) {
            for (i in 0 until filesArray.length()) {
                val obj = filesArray.optJSONObject(i) ?: continue
                val entry = RecentFileEntry(
                    extension = obj.optString("extension").trim(),
                    mimeType = obj.optString("mimeType").trim(),
                    displayName = obj.optString("displayName").trim()
                )
                if (entry.dedupKey.isNotEmpty()) recentFileEntries.add(entry)
            }
        }

        context.dataStore.edit { prefs ->
            prefs[THEME_KEY] = when (theme) {
                ThemeMode.SYSTEM -> "system"
                ThemeMode.LIGHT -> "light"
                ThemeMode.DARK -> "dark"
            }
            prefs[ADDITIONAL_APPS_KEY] = additional
            if (root.has("pinnedApps")) {
                prefs[PINNED_APPS_KEY] = pinned
            }
            prefs[EXCLUDED_APPS_KEY] = excluded
            if (root.has("disableApps")) {
                prefs[DISABLE_APPS_KEY] = disableApps
            }
            prefs[AUTO_OPEN_RULES_KEY] = serializeRules(rules)
            prefs[AUTO_OPEN_FILE_RULES_KEY] = serializeFileRules(fileRules)
            if (links.isNotEmpty()) {
                prefs[RECENT_LINKS_KEY] = links.take(MAX_RECENT_LINKS).joinToString("\n")
            }
            if (recentFileEntries.isNotEmpty()) {
                prefs[RECENT_FILES_KEY] = serializeRecentFiles(recentFileEntries.take(MAX_RECENT_FILES))
            }
            if (root.has("shizukuForkIntegration")) {
                prefs[SHIZUKU_FORK_INTEGRATION_KEY] = root.optBoolean("shizukuForkIntegration", false)
            }
            if (root.has("shizukuAuthToken")) {
                prefs[SHIZUKU_AUTH_TOKEN_KEY] = root.optString("shizukuAuthToken", "").trim()
            }
            if (root.has("shizukuPackage")) {
                prefs[SHIZUKU_PACKAGE_KEY] = root.optString("shizukuPackage", "").trim()
            }
            if (root.has("shizukuStartAction")) {
                prefs[SHIZUKU_START_ACTION_KEY] = root.optString("shizukuStartAction", "").trim()
            }
            if (root.has("shizukuStopAction")) {
                prefs[SHIZUKU_STOP_ACTION_KEY] = root.optString("shizukuStopAction", "").trim()
            }
            if (root.has("shizukuAutoStart")) {
                prefs[SHIZUKU_AUTO_START_KEY] = root.optBoolean("shizukuAutoStart", false)
            }
            if (root.has("shizukuAutoStop")) {
                prefs[SHIZUKU_AUTO_STOP_KEY] = root.optBoolean("shizukuAutoStop", false)
            }
            if (root.has("autoDisableOnLock")) {
                prefs[AUTO_DISABLE_ON_LOCK_KEY] = root.optBoolean("autoDisableOnLock", false)
            }
            if (root.has("autoDisableDelayMinutes")) {
                prefs[AUTO_DISABLE_DELAY_MINUTES_KEY] =
                    root.optInt("autoDisableDelayMinutes", DEFAULT_AUTO_DISABLE_DELAY_MINUTES)
                        .coerceIn(1, 1440)
            }
            if (root.has("widgetApps")) {
                prefs[WIDGET_APPS_KEY] = parseJsonStringSet(root.optJSONArray("widgetApps"))
            }
            prefs[AUTO_RESTORE_DONE_KEY] = true
        }

        val uiModeManager = context.getSystemService(UiModeManager::class.java)
        uiModeManager?.setApplicationNightMode(
            when (theme) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }
        )
        syncBackupToDocuments()
        true
    }

    suspend fun exportToUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val json = exportToJson()
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    suspend fun importFromUri(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull() ?: return@withContext false
        importFromJson(raw)
    }

    suspend fun autoRestoreIfEmpty(): Boolean = withContext(Dispatchers.IO) {
        autoRestoreMutex.withLock {
            val prefs = context.dataStore.data.first()
            if (prefs[AUTO_RESTORE_DONE_KEY] == true) return@withLock false

            val jsonFromMediaStore = readBackupFromMediaStore()
            if (jsonFromMediaStore != null && importFromJson(jsonFromMediaStore)) {
                return@withLock true
            }

            val shizukuReady = shizukuManager?.isServiceReady() == true
            if (shizukuReady) {
                val jsonFromShizuku = shizukuManager?.readFileAsync(backupDiskPath)
                if (jsonFromShizuku != null && importFromJson(jsonFromShizuku)) {
                    return@withLock true
                }
                context.dataStore.edit { it[AUTO_RESTORE_DONE_KEY] = true }
            }

            false
        }
    }

    private fun readBackupFromMediaStore(): String? {
        return runCatching {
            val resolver = context.contentResolver
            val collection = MediaStore.Files.getContentUri("external")
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf(BACKUP_FILE_NAME, "$BACKUP_RELATIVE_PATH%")

            val uri: Uri = resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    ContentUris.withAppendedId(collection, id)
                } else null
            } ?: return@runCatching null

            resolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull()
    }

    private suspend fun syncBackupToDocuments() = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = context.dataStore.data.first()
            val shizukuState = shizukuManager?.state?.value
            if (prefs[AUTO_RESTORE_DONE_KEY] != true &&
                shizukuState != null &&
                shizukuState != ShizukuManager.ShizukuState.NotInstalled
            ) {
                return@runCatching
            }
            val json = exportToJson()
            if (shizukuManager?.writeFileAsync(backupDiskPath, json) == true) {
                return@runCatching
            }

            val resolver = context.contentResolver
            val collection = MediaStore.Files.getContentUri("external")
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf(BACKUP_FILE_NAME, "$BACKUP_RELATIVE_PATH%")

            val existingUri: Uri? = resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    ContentUris.withAppendedId(collection, id)
                } else null
            }

            val targetUri = existingUri ?: resolver.insert(
                collection,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, BACKUP_FILE_NAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOCUMENTS}/Dalal"
                    )
                }
            ) ?: return@runCatching

            resolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
        }
    }

    private fun parseJsonStringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val result = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val item = array.optString(i).trim()
            if (item.isNotEmpty()) result.add(item)
        }
        return result
    }
}
