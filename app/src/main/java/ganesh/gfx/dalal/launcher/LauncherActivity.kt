package ganesh.gfx.dalal.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import ganesh.gfx.dalal.MainActivity
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.shizuku.ShizukuManager
import ganesh.gfx.dalal.ui.components.AutoOpeningOverlay
import ganesh.gfx.dalal.ui.screens.LauncherScreen
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.theme.WindowBlurEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class LauncherActivity : ComponentActivity() {

    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var appRepository: AppRepository
    private lateinit var shizukuManager: ShizukuManager

    private var allApps by mutableStateOf<List<InstalledApp>>(emptyList())
    private var isLoadingApps by mutableStateOf(true)
    private var launchingApp by mutableStateOf<InstalledApp?>(null)
    private var isFreezingAll by mutableStateOf(false)
    private var homeResetSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFormat(PixelFormat.TRANSLUCENT)
        enableEdgeToEdge()

        preferencesRepository = PreferencesRepository(applicationContext)
        val iconSizePx = (52f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        appRepository = AppRepository(packageManager, iconSizePx)
        shizukuManager = ShizukuManager(packageManager)
        preferencesRepository.attachShizuku(shizukuManager)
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
            val shizukuState by shizukuManager.state.collectAsState()
            val homePinnedPackages by preferencesRepository.homePinnedApps.collectAsState(
                initial = emptySet()
            )
            val disableListPackages by preferencesRepository.appsToDisable.collectAsState(
                initial = emptySet()
            )

            DalalTheme(darkTheme = darkTheme) {
                if (launchingApp != null) {
                    WindowBlurEffect(enabled = true, blurBehindRadius = 64)
                }

                LauncherScreen(
                    apps = allApps,
                    isLoading = isLoadingApps,
                    homePinnedPackages = homePinnedPackages,
                    disableListPackages = disableListPackages,
                    shizukuState = shizukuState,
                    isFreezingAll = isFreezingAll,
                    homeResetSignal = homeResetSignal,
                    appRepository = appRepository,
                    onLaunchApp = ::launchApp,
                    onToggleHomePin = { pkg ->
                        lifecycleScope.launch {
                            preferencesRepository.toggleHomePinnedApp(pkg)
                        }
                    },
                    onToggleAutoDisableList = { pkg ->
                        lifecycleScope.launch {
                            preferencesRepository.toggleAppToDisable(pkg)
                        }
                    },
                    onToggleAppEnabled = ::toggleAppEnabled,
                    onFreezeAll = ::freezeSelectedApps,
                    onOpenAppInfo = ::openAppInfo,
                    onRequestShizukuPermission = { shizukuManager.requestPermission() },
                    onOpenDalalManager = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                )

                launchingApp?.let { app ->
                    AutoOpeningOverlay(app = app)
                }
            }
        }

        refreshApps()
    }

    override fun onResume() {
        super.onResume()
        shizukuManager.refreshState()
        refreshApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        homeResetSignal++
        refreshApps()
    }

    override fun onDestroy() {
        shizukuManager.unregisterListeners()
        super.onDestroy()
    }

    private fun refreshApps() {
        lifecycleScope.launch {
            val loaded = appRepository.getEnabledApps(
                includeDisabled = true,
                includeLinkHandlers = false
            )
            allApps = loaded
            isLoadingApps = false
        }
    }

    private fun launchApp(app: InstalledApp) {
        if (launchingApp != null) return
        lifecycleScope.launch {
            val currentlyEnabled = withContext(Dispatchers.IO) {
                runCatching {
                    packageManager.getApplicationInfo(app.packageName, 0).enabled
                }.getOrDefault(app.isEnabled)
            }

            if (currentlyEnabled) {
                val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launchIntent)
                } else {
                    Toast.makeText(this@LauncherActivity, "Cannot launch ${app.appName}", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            // App is disabled — show frosted overlay, enable via Shizuku, then launch
            val iconBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val info = packageManager.getApplicationInfo(
                        app.packageName,
                        PackageManager.MATCH_DISABLED_COMPONENTS
                    )
                    val px = (96f * resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
                    info.loadIcon(packageManager).toBitmap(width = px, height = px)
                }.getOrNull()
            }
            val startMs = SystemClock.elapsedRealtime()
            launchingApp = app.copy(icon = iconBitmap ?: app.icon)

            shizukuManager.refreshState()
            if (shizukuManager.state.value !is ShizukuManager.ShizukuState.Ready) {
                launchingApp = null
                Toast.makeText(
                    this@LauncherActivity,
                    "Shizuku required to enable ${app.appName}",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            val enabledResult = shizukuManager.enablePackageAsync(app.packageName)
            if (!enabledResult.success) {
                launchingApp = null
                Toast.makeText(
                    this@LauncherActivity,
                    "Failed to enable ${app.appName}",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            var launchIntent: Intent? = null
            for (attempt in 0 until 15) {
                launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) break
                delay(100)
            }

            val elapsed = SystemClock.elapsedRealtime() - startMs
            if (elapsed < 320L) {
                delay(320L - elapsed)
            }

            launchingApp = null
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
                refreshApps()
            } else {
                Toast.makeText(
                    this@LauncherActivity,
                    "Enabled ${app.appName}, but no launcher activity found",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun toggleAppEnabled(app: InstalledApp) {
        lifecycleScope.launch {
            shizukuManager.refreshState()
            if (shizukuManager.state.value !is ShizukuManager.ShizukuState.Ready) {
                Toast.makeText(this@LauncherActivity, "Shizuku is not ready", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val result = if (app.isEnabled) {
                shizukuManager.disablePackageAsync(app.packageName)
            } else {
                shizukuManager.enablePackageAsync(app.packageName)
            }
            if (result.success) {
                refreshApps()
            } else {
                Toast.makeText(
                    this@LauncherActivity,
                    "Failed to ${if (app.isEnabled) "disable" else "enable"} ${app.appName}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun freezeSelectedApps() {
        if (isFreezingAll) return
        lifecycleScope.launch {
            val selected = withContext(Dispatchers.IO) {
                preferencesRepository.appsToDisable.first()
            }
            if (selected.isEmpty()) {
                Toast.makeText(this@LauncherActivity, "No apps in Auto-Disable list", Toast.LENGTH_SHORT).show()
                return@launch
            }
            shizukuManager.refreshState()
            if (shizukuManager.state.value !is ShizukuManager.ShizukuState.Ready) {
                Toast.makeText(this@LauncherActivity, "Shizuku is not ready", Toast.LENGTH_SHORT).show()
                return@launch
            }
            isFreezingAll = true
            var count = 0
            for (pkg in selected) {
                val enabled = withContext(Dispatchers.IO) {
                    runCatching {
                        packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS).enabled
                    }.getOrDefault(false)
                }
                if (enabled && shizukuManager.disablePackageAsync(pkg).success) {
                    count++
                }
            }
            isFreezingAll = false
            refreshApps()
            Toast.makeText(
                this@LauncherActivity,
                if (count > 0) "Disabled $count app${if (count == 1) "" else "s"}" else "All selected apps already disabled",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
