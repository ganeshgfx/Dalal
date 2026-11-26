package ganesh.gfx.dalal.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "dalal_preferences")

class PreferencesRepository(private val context: Context) {

    companion object {
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val ADDITIONAL_APPS_KEY = stringSetPreferencesKey("additional_apps")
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

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[THEME_KEY] = when (mode) {
                ThemeMode.SYSTEM -> "system"
                ThemeMode.LIGHT -> "light"
                ThemeMode.DARK -> "dark"
            }
        }
    }

    suspend fun toggleAdditionalApp(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[ADDITIONAL_APPS_KEY] ?: emptySet()
            prefs[ADDITIONAL_APPS_KEY] = if (packageName in current) {
                current - packageName
            } else {
                current + packageName
            }
        }
    }
}
