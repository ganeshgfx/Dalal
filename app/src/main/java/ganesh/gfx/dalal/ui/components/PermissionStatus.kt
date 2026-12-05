package ganesh.gfx.dalal.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

@Composable
fun PermissionStatus(
    state: DispatcherViewModel.ShizukuUiState,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state) {
        is DispatcherViewModel.ShizukuUiState.NotInstalled -> {
            StatusCard(
                icon = { Icon(Icons.Outlined.Error, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp)) },
                title = "Shizuku Not Installed",
                description = "Shizuku is required to enable disabled apps. Please install Shizuku from the Play Store or GitHub.",
                modifier = modifier
            )
        }
        is DispatcherViewModel.ShizukuUiState.NotRunning -> {
            StatusCard(
                icon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp)) },
                title = "Shizuku Not Running",
                description = "Start Shizuku via wireless debugging or root to enable app management.",
                modifier = modifier
            )
        }
        is DispatcherViewModel.ShizukuUiState.NoPermission -> {
            StatusCard(
                icon = { Icon(Icons.Outlined.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp)) },
                title = "Permission Required",
                description = "Dalal needs Shizuku permission to enable disabled apps.",
                actionLabel = "Grant Permission",
                onAction = onRequestPermission,
                modifier = modifier
            )
        }
        is DispatcherViewModel.ShizukuUiState.Error -> {
            StatusCard(
                icon = { Icon(Icons.Outlined.Error, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp)) },
                title = "Shizuku Error",
                description = state.message,
                modifier = modifier
            )
        }
        else -> { /* Ready or Checking — no status card needed */ }
    }
}

@Composable
private fun StatusCard(
    icon: @Composable () -> Unit,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        tint = MaterialTheme.colorScheme.surfaceContainerHigh,
        alpha = 0.68f,
        fallbackAlpha = 0.90f
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            icon()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
