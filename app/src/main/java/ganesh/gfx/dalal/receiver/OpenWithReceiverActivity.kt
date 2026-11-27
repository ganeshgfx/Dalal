package ganesh.gfx.dalal.receiver

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.ui.screens.OpenWithScreen
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.viewmodel.OpenWithViewModel

/**
 * Receives ACTION_SEND, ACTION_SEND_MULTIPLE, and file/content ACTION_VIEW intents
 * and shows the Open With / Share bottom sheet.
 */
class OpenWithReceiverActivity : ComponentActivity() {

    private val viewModel: OpenWithViewModel by viewModels()
    private var currentFileState by mutableStateOf<IncomingFile?>(null)

    override fun onResume() {
        super.onResume()
        viewModel.refreshShizukuState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        enableEdgeToEdge()

        val incomingFile = intent?.let { IncomingFile.fromIntent(it, contentResolver) }
        if (incomingFile == null) {
            Toast.makeText(this, "No file found to open", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        currentFileState = incomingFile
        viewModel.setIncomingFile(incomingFile)

        setContent {
            val themeMode by viewModel.preferencesRepository.themeMode.collectAsState(
                initial = PreferencesRepository.ThemeMode.SYSTEM
            )
            val darkTheme = when (themeMode) {
                PreferencesRepository.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                PreferencesRepository.ThemeMode.LIGHT -> false
                PreferencesRepository.ThemeMode.DARK -> true
            }
            val activeFile = currentFileState ?: return@setContent
            DalalTheme(darkTheme = darkTheme) {
                OpenWithScreen(
                    viewModel = viewModel,
                    incomingFile = activeFile,
                    onDismiss = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val incomingFile = IncomingFile.fromIntent(intent, contentResolver)
        if (incomingFile != null) {
            currentFileState = incomingFile
            viewModel.setIncomingFile(incomingFile)
        } else {
            Toast.makeText(this, "No file found to open", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
