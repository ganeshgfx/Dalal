package ganesh.gfx.dalal.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.ui.components.PermissionStatus
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

@Composable
fun SetupScreen(
    viewModel: DispatcherViewModel,
    onNavigateToSettings: () -> Unit,
    onNavigateToDisableApps: () -> Unit
) {
    val shizukuState by viewModel.shizukuUiState.collectAsState()
    val appsToDisable by viewModel.preferencesRepository.appsToDisable.collectAsState(
        initial = emptySet()
    )
    val disableState by viewModel.disableAppsState.collectAsState()
    val lastLaunchedApp by viewModel.lastLaunchedApp.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(disableState) {
        if (disableState is DispatcherViewModel.DisableAppsState.Completed) {
            val result = disableState as DispatcherViewModel.DisableAppsState.Completed
            val message = when {
                result.errorMessage != null && result.disabledCount == 0 -> result.errorMessage
                result.failedCount > 0 ->
                    "Disabled ${result.disabledCount}, failed ${result.failedCount}: ${result.errorMessage.orEmpty()}"
                result.disabledCount > 0 ->
                    "Disabled ${result.disabledCount} ${if (result.disabledCount == 1) "app" else "apps"}"
                else -> "All selected apps already disabled"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearDisableAppsState()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Link,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Dalal",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Link Dispatcher",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Share or open a link, and Dalal will find disabled apps that can handle it. Select one to enable it via Shizuku and open the link.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Shizuku status
        PermissionStatus(
            state = shizukuState,
            onRequestPermission = { viewModel.requestShizukuPermission() },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalButton(onClick = onNavigateToDisableApps) {
                Text("Disable Apps")
            }
            Button(onClick = onNavigateToSettings) {
                Text("Settings")
            }
        }

        val lastApp = lastLaunchedApp
        if (lastApp != null) {
            Spacer(modifier = Modifier.height(12.dp))
            val isBusy = disableState is DispatcherViewModel.DisableAppsState.Disabling ||
                disableState is DispatcherViewModel.DisableAppsState.Enabling
            Button(
                onClick = { viewModel.disableSingleApp(lastApp) },
                enabled = !isBusy
            ) {
                Text(if (isBusy) "Disabling…" else "Disable ${lastApp.appName}")
            }
        } else if (appsToDisable.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            val isDisabling = disableState is DispatcherViewModel.DisableAppsState.Disabling
            Button(
                onClick = { viewModel.disableSelectedApps() },
                enabled = !isDisabling
            ) {
                Text(
                    if (isDisabling) {
                        val p = disableState as DispatcherViewModel.DisableAppsState.Disabling
                        "Disabling ${p.current}/${p.total}…"
                    } else {
                        "Disable Selected (${appsToDisable.size})"
                    }
                )
            }
        }
    }
}
