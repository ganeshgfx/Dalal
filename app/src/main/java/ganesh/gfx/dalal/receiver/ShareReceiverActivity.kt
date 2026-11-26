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
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.IncomingLink
import ganesh.gfx.dalal.ui.screens.DispatcherScreen
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

/**
 * Receives ACTION_SEND intents (shared links from other apps).
 */
class ShareReceiverActivity : ComponentActivity() {

    private val viewModel: DispatcherViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshShizukuState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        enableEdgeToEdge()

        val incomingLink = intent?.let { IncomingLink.fromSendIntent(it) }

        if (incomingLink == null) {
            Toast.makeText(this, "No link found in shared content", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        viewModel.setIncomingLink(incomingLink)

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
                DispatcherScreen(
                    viewModel = viewModel,
                    incomingLink = incomingLink,
                    onDismiss = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingLink = IncomingLink.fromSendIntent(intent)
        if (incomingLink != null) {
            viewModel.setIncomingLink(incomingLink)
        } else {
            Toast.makeText(this, "No link found", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
