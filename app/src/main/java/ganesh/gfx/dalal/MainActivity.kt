package ganesh.gfx.dalal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.service.ScreenLockMonitorService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ganesh.gfx.dalal.ui.screens.AdditionalAppsScreen
import ganesh.gfx.dalal.ui.screens.AutoOpenFilesScreen
import ganesh.gfx.dalal.ui.screens.AutoOpenLinksScreen
import ganesh.gfx.dalal.ui.screens.DisableAppsScreen
import ganesh.gfx.dalal.ui.screens.ExcludedAppsScreen
import ganesh.gfx.dalal.ui.screens.SettingsScreen
import ganesh.gfx.dalal.ui.screens.SetupScreen
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

private enum class MainRoute {
    SETUP,
    SETTINGS,
    AUTO_OPEN_LINKS,
    AUTO_OPEN_FILES,
    ADDITIONAL_APPS,
    EXCLUDED_APPS,
    DISABLE_APPS
}

class MainActivity : ComponentActivity() {

    private val viewModel: DispatcherViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshShizukuState()
        lifecycleScope.launch {
            val enabled = viewModel.preferencesRepository.autoDisableOnLock.first()
            ScreenLockMonitorService.sync(this@MainActivity, enabled)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val autoDisableOnLock by viewModel.preferencesRepository.autoDisableOnLock.collectAsState(
                initial = false
            )
            LaunchedEffect(autoDisableOnLock) {
                ScreenLockMonitorService.sync(this@MainActivity, autoDisableOnLock)
            }
            val themeMode by viewModel.preferencesRepository.themeMode.collectAsState(
                initial = PreferencesRepository.ThemeMode.SYSTEM
            )
            val darkTheme = when (themeMode) {
                PreferencesRepository.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                PreferencesRepository.ThemeMode.LIGHT -> false
                PreferencesRepository.ThemeMode.DARK -> true
            }
            DalalTheme(darkTheme = darkTheme) {
                var currentRoute by rememberSaveable { mutableStateOf(MainRoute.SETUP) }
                var disableAppsReturnRoute by rememberSaveable { mutableStateOf(MainRoute.SETTINGS) }

                when (currentRoute) {
                    MainRoute.SETUP -> {
                        Scaffold(modifier = Modifier.fillMaxSize()) { _ ->
                            SetupScreen(
                                viewModel = viewModel,
                                onNavigateToSettings = { currentRoute = MainRoute.SETTINGS },
                                onNavigateToDisableApps = {
                                    disableAppsReturnRoute = MainRoute.SETUP
                                    currentRoute = MainRoute.DISABLE_APPS
                                }
                            )
                        }
                    }
                    MainRoute.SETTINGS -> {
                        SettingsScreen(
                            viewModel = viewModel,
                            onNavigateToAutoOpen = { currentRoute = MainRoute.AUTO_OPEN_LINKS },
                            onNavigateToAutoOpenFiles = { currentRoute = MainRoute.AUTO_OPEN_FILES },
                            onNavigateToAdditionalApps = { currentRoute = MainRoute.ADDITIONAL_APPS },
                            onNavigateToExcludedApps = { currentRoute = MainRoute.EXCLUDED_APPS },
                            onNavigateToDisableApps = {
                                disableAppsReturnRoute = MainRoute.SETTINGS
                                currentRoute = MainRoute.DISABLE_APPS
                            },
                            onBack = { currentRoute = MainRoute.SETUP }
                        )
                    }
                    MainRoute.AUTO_OPEN_LINKS -> {
                        AutoOpenLinksScreen(
                            viewModel = viewModel,
                            onBack = { currentRoute = MainRoute.SETTINGS }
                        )
                    }
                    MainRoute.AUTO_OPEN_FILES -> {
                        AutoOpenFilesScreen(
                            viewModel = viewModel,
                            onBack = { currentRoute = MainRoute.SETTINGS }
                        )
                    }
                    MainRoute.ADDITIONAL_APPS -> {
                        AdditionalAppsScreen(
                            viewModel = viewModel,
                            onBack = { currentRoute = MainRoute.SETTINGS }
                        )
                    }
                    MainRoute.EXCLUDED_APPS -> {
                        ExcludedAppsScreen(
                            viewModel = viewModel,
                            onBack = { currentRoute = MainRoute.SETTINGS }
                        )
                    }
                    MainRoute.DISABLE_APPS -> {
                        DisableAppsScreen(
                            viewModel = viewModel,
                            onBack = { currentRoute = disableAppsReturnRoute }
                        )
                    }
                }
            }
        }
    }
}
