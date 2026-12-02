package ganesh.gfx.dalal.widget

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.shizuku.ShizukuManager
import ganesh.gfx.dalal.ui.components.AutoOpeningOverlay
import ganesh.gfx.dalal.ui.theme.DalalTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Translucent activity launched from the 1x1 "Disable All Apps" home screen widget.
 * Disables all enabled apps in the user's disable list via Shizuku.
 */
class DisableAllWidgetActivity : ComponentActivity() {

    companion object {
        const val ACTION_DISABLE_ALL = "ganesh.gfx.dalal.action.WIDGET_DISABLE_ALL"
        private const val SPLASH_MIN_MS = 320L

        fun createIntent(context: Context): Intent {
            return Intent(context, DisableAllWidgetActivity::class.java).apply {
                action = ACTION_DISABLE_ALL
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }
    }

    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var shizukuManager: ShizukuManager
    private var activeApp by mutableStateOf<InstalledApp?>(null)
    private var isRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        enableEdgeToEdge()

        preferencesRepository = PreferencesRepository(applicationContext)
        shizukuManager = ShizukuManager(packageManager)
        shizukuManager.registerListeners()

        setContent {
            val themeMode by preferencesRepository.themeMode.collectAsState(
                initial = PreferencesRepository.ThemeMode.SYSTEM
            )
            val darkTheme = when (themeMode) {
                PreferencesRepository.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                PreferencesRepository.ThemeMode.LIGHT -> false
                PreferencesRepository.ThemeMode.DARK -> true
            }
            DalalTheme(darkTheme = darkTheme) {
                activeApp?.let { app ->
                    AutoOpeningOverlay(
                        app = app,
                        hapticKey = Unit
                    )
                }
            }
        }

        disableAllSelectedApps()
    }

    override fun onDestroy() {
        shizukuManager.unregisterListeners()
        super.onDestroy()
    }

    private fun disableAllSelectedApps() {
        if (isRunning) return
        isRunning = true

        lifecycleScope.launch {
            val selectedPackages = withContext(Dispatchers.IO) {
                preferencesRepository.appsToDisable.first()
            }
            if (selectedPackages.isEmpty()) {
                finishWithToast("No apps selected to disable")
                return@launch
            }

            val iconSizePx = (56f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
            val toDisable = withContext(Dispatchers.IO) {
                selectedPackages.mapNotNull { pkg ->
                    if (pkg == packageName) return@mapNotNull null
                    val appInfo = runCatching {
                        packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                    }.getOrNull() ?: return@mapNotNull null
                    if (!appInfo.enabled) return@mapNotNull null
                    val label = runCatching {
                        appInfo.loadLabel(packageManager).toString()
                    }.getOrDefault(pkg)
                    val icon = runCatching {
                        appInfo.loadIcon(packageManager).toBitmap(width = iconSizePx, height = iconSizePx)
                    }.getOrNull()
                    InstalledApp(
                        packageName = pkg,
                        appName = label,
                        icon = icon,
                        activityName = "",
                        isEnabled = true,
                        enabledState = packageManager.getApplicationEnabledSetting(pkg)
                    )
                }
            }

            if (toDisable.isEmpty()) {
                finishWithToast("All selected apps already disabled")
                return@launch
            }

            activeApp = toDisable.first()
            val splashStartMs = SystemClock.elapsedRealtime()

            val shizukuState = withContext(Dispatchers.IO) {
                shizukuManager.prepareForEnable(applicationContext, preferencesRepository)
            }
            when (shizukuState) {
                is ShizukuManager.ShizukuState.NotInstalled -> {
                    finishWithToast("Shizuku is not installed")
                    return@launch
                }
                is ShizukuManager.ShizukuState.NoPermission -> {
                    shizukuManager.requestPermission()
                    finishWithToast("Grant Shizuku permission and try again")
                    return@launch
                }
                is ShizukuManager.ShizukuState.NotRunning -> {
                    finishWithToast("Shizuku is not running")
                    return@launch
                }
                is ShizukuManager.ShizukuState.Error -> {
                    finishWithToast("Shizuku error: ${shizukuState.message}")
                    return@launch
                }
                is ShizukuManager.ShizukuState.Ready -> Unit
            }

            var disabledCount = 0
            var failedCount = 0
            var firstError: String? = null

            for (app in toDisable) {
                activeApp = app
                val result = withContext(Dispatchers.IO) {
                    shizukuManager.disablePackageAsync(app.packageName)
                }
                if (result.success) {
                    disabledCount++
                } else {
                    failedCount++
                    if (firstError == null) {
                        firstError = "${app.appName}: ${result.message}"
                    }
                }
            }

            withContext(Dispatchers.IO) {
                shizukuManager.autoStopIfEnabled(applicationContext, preferencesRepository)
            }

            val remaining = SPLASH_MIN_MS - (SystemClock.elapsedRealtime() - splashStartMs)
            if (remaining > 0) delay(remaining)

            val summary = if (failedCount == 0) {
                "Disabled $disabledCount ${if (disabledCount == 1) "app" else "apps"}"
            } else {
                "Disabled $disabledCount, failed $failedCount${firstError?.let { ": $it" } ?: ""}"
            }
            finishWithToast(summary)
        }
    }

    private fun finishWithToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
