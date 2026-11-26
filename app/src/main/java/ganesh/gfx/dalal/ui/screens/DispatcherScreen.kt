package ganesh.gfx.dalal.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.domain.model.IncomingLink
import ganesh.gfx.dalal.ui.components.AppGridItem
import ganesh.gfx.dalal.ui.components.LinkPreview
import ganesh.gfx.dalal.ui.components.LoadingIndicator
import ganesh.gfx.dalal.ui.components.PermissionStatus
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DispatcherScreen(
    viewModel: DispatcherViewModel,
    incomingLink: IncomingLink,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val shizukuState by viewModel.shizukuUiState.collectAsState()
    val searchQuery by viewModel.query.collectAsState()
    val filteredApps by viewModel.filteredApps.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header
            Text(
                text = "Open with",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                text = "Select a disabled application",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Link preview
            LinkPreview(
                uri = incomingLink.uri,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Shizuku status (shown when not ready)
            if (shizukuState !is DispatcherViewModel.ShizukuUiState.Ready &&
                shizukuState !is DispatcherViewModel.ShizukuUiState.Checking
            ) {
                PermissionStatus(
                    state = shizukuState,
                    onRequestPermission = { viewModel.requestShizukuPermission() },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            // Content
            AnimatedContent(
                targetState = uiState,
                label = "dispatcher_content"
            ) { state ->
                when (state) {
                    is DispatcherViewModel.UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator("Finding disabled apps…")
                        }
                    }
                    is DispatcherViewModel.UiState.AppsFound -> {
                        Column {
                            // Search field
                            if (state.apps.size > 4) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { viewModel.updateSearchQuery(it) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    placeholder = { Text("Search applications") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.large
                                )
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 88.dp),
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = filteredApps,
                                    key = { it.packageName }
                                ) { app ->
                                    AppGridItem(
                                        appName = app.appName,
                                        icon = app.icon,
                                        onClick = { viewModel.selectApp(app) },
                                        enabled = state !is DispatcherViewModel.UiState.Enabling
                                    )
                                }
                            }
                        }
                    }
                    is DispatcherViewModel.UiState.NoAppsFound -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SearchOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            Text(
                                text = "No disabled apps found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "No disabled applications can handle this link.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    is DispatcherViewModel.UiState.Enabling -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator("Enabling ${state.app.appName}…")
                        }
                    }
                    is DispatcherViewModel.UiState.LaunchSuccess -> {
                        // Dismiss immediately on success
                        onDismiss()
                    }
                    is DispatcherViewModel.UiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Error",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                            )
                            androidx.compose.material3.TextButton(
                                onClick = { viewModel.refreshApps() }
                            ) {
                                Text("Try Again")
                            }
                        }
                    }
                }
            }
        }
    }
}
