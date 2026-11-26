package ganesh.gfx.dalal.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: DispatcherViewModel,
    onBack: () -> Unit
) {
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
    var showAdditionalAppsPicker by remember { mutableStateOf(false) }
    var showExcludedAppsPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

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
                    val themeModes = PreferencesRepository.ThemeMode.entries.toList()
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            onClick = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    viewModel.preferencesRepository.setThemeMode(PreferencesRepository.ThemeMode.SYSTEM)
                                }
                            },
                            selected = themeMode == PreferencesRepository.ThemeMode.SYSTEM,
                            label = { Text("System") }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            onClick = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    viewModel.preferencesRepository.setThemeMode(PreferencesRepository.ThemeMode.LIGHT)
                                }
                            },
                            selected = themeMode == PreferencesRepository.ThemeMode.LIGHT,
                            label = { Text("Light") }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            onClick = {
                                CoroutineScope(Dispatchers.IO).launch {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdditionalAppsPicker = true }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showExcludedAppsPicker = true }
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

    if (showAdditionalAppsPicker) {
        AppPickerDialog(
            title = "Additional Enabled Apps",
            description = "Selected apps appear in the link sheet only if they support the opened link.",
            emptyText = "No matching enabled apps",
            selectedPackages = additionalApps,
            loadApps = { viewModel.appRepository.getEnabledApps() },
            onToggleApp = { pkg ->
                scope.launch {
                    viewModel.preferencesRepository.toggleAdditionalApp(pkg)
                }
            },
            onDismiss = { showAdditionalAppsPicker = false }
        )
    }

    if (showExcludedAppsPicker) {
        AppPickerDialog(
            title = "Excluded Apps",
            description = "Selected apps are hidden from the link sheet even if they support the link.",
            emptyText = "No matching apps",
            selectedPackages = excludedApps,
            loadApps = { viewModel.appRepository.getEnabledApps(includeDisabled = true) },
            onToggleApp = { pkg ->
                scope.launch {
                    viewModel.preferencesRepository.toggleExcludedApp(pkg)
                }
            },
            onDismiss = { showExcludedAppsPicker = false }
        )
    }
}

@Composable
private fun AppPickerDialog(
    title: String,
    description: String,
    emptyText: String,
    selectedPackages: Set<String>,
    loadApps: suspend () -> List<InstalledApp>,
    onToggleApp: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        apps = loadApps()
    }

    val filteredApps = remember(apps, query, selectedPackages) {
        val list = apps ?: return@remember emptyList()
        val matching = if (query.isBlank()) {
            list
        } else {
            list.filter {
                it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        }
        matching.sortedWith(
            compareByDescending<InstalledApp> { it.packageName in selectedPackages }
                .thenBy { it.appName.lowercase() }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )

                if (apps == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = emptyText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = app.packageName in selectedPackages
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = app.appName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = app.packageName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingContent = {
                                    val icon = app.icon
                                    if (icon != null) {
                                        Image(
                                            bitmap = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    }
                                },
                                trailingContent = {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { onToggleApp(app.packageName) }
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleApp(app.packageName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
