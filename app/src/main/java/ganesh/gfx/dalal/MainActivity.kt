package ganesh.gfx.dalal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.ui.screens.SettingsScreen
import ganesh.gfx.dalal.ui.screens.SetupScreen
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: DispatcherViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshShizukuState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.preferencesRepository.themeMode.collectAsState(
                initial = PreferencesRepository.ThemeMode.SYSTEM
            )
            val darkTheme = when (themeMode) {
                PreferencesRepository.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                PreferencesRepository.ThemeMode.LIGHT -> false
                PreferencesRepository.ThemeMode.DARK -> true
            }
            DalalTheme(darkTheme = darkTheme) {
                var showSettings by rememberSaveable { mutableStateOf(false) }

                if (showSettings) {
                    SettingsScreen(
                        viewModel = viewModel,
                        onBack = { showSettings = false }
                    )
                } else {
                    Scaffold(modifier = Modifier.fillMaxSize()) { _ ->
                        SetupScreen(
                            viewModel = viewModel,
                            onNavigateToSettings = { showSettings = true }
                        )
                    }
                }
            }
        }
    }
}
