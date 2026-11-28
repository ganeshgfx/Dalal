package ganesh.gfx.dalal.receiver

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.shizuku.ShizukuManager
import ganesh.gfx.dalal.ui.theme.DalalTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Translucent activity launched from pinned home screen shortcuts.
 * Enables the target app via Shizuku if needed, then launches it.
 */
class ShortcutLaunchActivity : ComponentActivity() {

    companion object {
        const val ACTION_LAUNCH_APP = "ganesh.gfx.dalal.action.LAUNCH_APP"
        const val EXTRA_PACKAGE_NAME = "package_name"

        fun createLaunchIntent(context: Context, packageName: String): Intent {
            return Intent(context, ShortcutLaunchActivity::class.java).apply {
                action = ACTION_LAUNCH_APP
                putExtra(EXTRA_PACKAGE_NAME, packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }
    }

    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var shizukuManager: ShizukuManager
    private var statusMessage by mutableStateOf<String?>(null)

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
                val msg = statusMessage
                if (msg != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            tonalElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onDestroy() {
        shizukuManager.unregisterListeners()
        super.onDestroy()
    }

    private fun handleIntent(intent: Intent?) {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE_NAME)?.trim().orEmpty()
        if (pkg.isEmpty()) {
            finishWithToast("Invalid shortcut")
            return
        }

        lifecycleScope.launch {
            val appInfo = withContext(Dispatchers.IO) {
                runCatching {
                    packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                }.getOrNull()
            }
            if (appInfo == null) {
                finishWithToast("App not installed")
                return@launch
            }

            val appLabel = withContext(Dispatchers.IO) {
                runCatching { appInfo.loadLabel(packageManager).toString() }.getOrDefault(pkg)
            }

            if (!appInfo.enabled) {
                statusMessage = "Enabling $appLabel…"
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

                val enableResult = withContext(Dispatchers.IO) {
                    shizukuManager.enablePackageAsync(pkg)
                }
                if (!enableResult.success) {
                    finishWithToast("Failed to enable $appLabel: ${enableResult.message}")
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    shizukuManager.autoStopIfEnabled(applicationContext, preferencesRepository)
                }
            }

            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent == null) {
                finishWithToast("$appLabel has no launchable activity")
                return@launch
            }

            try {
                startActivity(launchIntent)
                finish()
            } catch (e: Exception) {
                finishWithToast("Failed to open $appLabel: ${e.message}")
            }
        }
    }

    private fun finishWithToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
