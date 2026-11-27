package ganesh.gfx.dalal.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: DispatcherViewModel,
    onNavigateToAutoOpen: () -> Unit,
    onNavigateToAutoOpenFiles: () -> Unit,
    onNavigateToAdditionalApps: () -> Unit,
    onNavigateToExcludedApps: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val shizukuState by viewModel.shizukuUiState.collectAsState()
    val themeMode by viewModel.preferencesRepository.themeMode.collectAsState(
        initial = PreferencesRepository.ThemeMode.SYSTEM
    )
    val additionalApps by viewModel.preferencesRepository.additionalApps.collectAsState(
        initial = emptySet()
    )
    val excludedApps by viewModel.preferencesRepository.excludedApps.collectAsState(
        initial = emptySet()
    )
    val autoOpenRules by viewModel.preferencesRepository.autoOpenRules.collectAsState(
        initial = emptyList()
    )
    val autoOpenFileRules by viewModel.preferencesRepository.autoOpenFileRules.collectAsState(
        initial = emptyList()
    )
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = viewModel.preferencesRepository.importFromUri(uri)
                Toast.makeText(
                    context,
                    if (ok) "Settings restored" else "Invalid backup file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            // Shizuku Status Section
            Text(
                text = "Shizuku",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                headlineContent = { Text("Connection Status") },
                supportingContent = {
                    Text(
                        when (shizukuState) {
                            is DispatcherViewModel.ShizukuUiState.Checking -> "Checking…"
                            is DispatcherViewModel.ShizukuUiState.NotInstalled -> "Not Installed"
                            is DispatcherViewModel.ShizukuUiState.NotRunning -> "Not Running"
                            is DispatcherViewModel.ShizukuUiState.NoPermission -> "Permission Required"
                            is DispatcherViewModel.ShizukuUiState.Ready -> "Connected"
                            is DispatcherViewModel.ShizukuUiState.Error -> "Error"
                        }
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = when (shizukuState) {
                            is DispatcherViewModel.ShizukuUiState.Ready -> Icons.Outlined.CheckCircle
                            is DispatcherViewModel.ShizukuUiState.NoPermission -> Icons.Outlined.Warning
                            is DispatcherViewModel.ShizukuUiState.Error -> Icons.Outlined.Error
                            else -> Icons.Outlined.Info
                        },
                        contentDescription = null,
                        tint = when (shizukuState) {
                            is DispatcherViewModel.ShizukuUiState.Ready -> MaterialTheme.colorScheme.primary
                            is DispatcherViewModel.ShizukuUiState.Error,
                            is DispatcherViewModel.ShizukuUiState.NotInstalled -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            )

            if (shizukuState is DispatcherViewModel.ShizukuUiState.NoPermission) {
                ListItem(
                    headlineContent = { Text("Grant Permission") },
                    supportingContent = { Text("Tap to request Shizuku permission") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.requestShizukuPermission() },
                    leadingContent = {
                        Icon(Icons.Outlined.Info, contentDescription = null)
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Theme Section
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                headlineContent = { Text("Theme") },
                supportingContent = {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    viewModel.preferencesRepository.setThemeMode(PreferencesRepository.ThemeMode.SYSTEM)
                                }
                            },
                            selected = themeMode == PreferencesRepository.ThemeMode.SYSTEM,
                            label = { Text("System") }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    viewModel.preferencesRepository.setThemeMode(PreferencesRepository.ThemeMode.LIGHT)
                                }
                            },
                            selected = themeMode == PreferencesRepository.ThemeMode.LIGHT,
                            label = { Text("Light") }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    viewModel.preferencesRepository.setThemeMode(PreferencesRepository.ThemeMode.DARK)
                                }
                            },
                            selected = themeMode == PreferencesRepository.ThemeMode.DARK,
                            label = { Text("Dark") }
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Dispatcher Section
            Text(
                text = "Dispatcher",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                headlineContent = { Text("Auto-Open Links") },
                supportingContent = {
                    val count = autoOpenRules.size
                    Text(
                        if (count == 0) {
                            "Set default app for specific domains or deeplinks"
                        } else {
                            "$count ${if (count == 1) "rule" else "rules"} configured"
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToAutoOpen)
            )

            ListItem(
                headlineContent = { Text("Auto-Open Files") },
                supportingContent = {
                    val count = autoOpenFileRules.size
                    Text(
                        if (count == 0) {
                            "Set default app for specific extensions or MIME types"
                        } else {
                            "$count ${if (count == 1) "rule" else "rules"} configured"
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Outlined.Description, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToAutoOpenFiles)
            )

            ListItem(
                headlineContent = { Text("Additional Enabled Apps") },
                supportingContent = {
                    val count = additionalApps.size
                    Text(
                        if (count == 0) {
                            "Include selected enabled apps when they support the link"
                        } else {
                            "$count ${if (count == 1) "app" else "apps"} selected (shown when matching link)"
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Outlined.Apps, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToAdditionalApps)
            )

            ListItem(
                headlineContent = { Text("Excluded Apps") },
                supportingContent = {
                    val count = excludedApps.size
                    Text(
                        if (count == 0) {
                            "Hide selected apps from the link sheet"
                        } else {
                            "$count ${if (count == 1) "app" else "apps"} excluded"
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Outlined.Block, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToExcludedApps)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Backup & Restore Section
            Text(
                text = "Backup & Restore",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                headlineContent = { Text("Import Settings") },
                supportingContent = { Text("Auto-saved to Documents/Dalal/${PreferencesRepository.BACKUP_FILE_NAME}. Tap to restore.") },
                leadingContent = {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        importLauncher.launch(arrayOf("application/json"))
                    }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // About Section
            Text(
                text = "About",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                headlineContent = { Text("Dalal — Link Dispatcher") },
                supportingContent = { Text("Enable disabled apps to handle incoming links via Shizuku.") },
                leadingContent = {
                    Icon(Icons.Outlined.Info, contentDescription = null)
                }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
