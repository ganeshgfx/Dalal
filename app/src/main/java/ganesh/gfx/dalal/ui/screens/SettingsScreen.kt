package ganesh.gfx.dalal.ui.screens

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ganesh.gfx.dalal.assistant.OcrAssistActivity
import ganesh.gfx.dalal.assistant.OcrVoiceInteractionService
import ganesh.gfx.dalal.assistant.openAssistantSettings
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.launcher.LauncherActivity
import ganesh.gfx.dalal.service.ScreenLockMonitorService
import ganesh.gfx.dalal.shizuku.ShizukuManager
import ganesh.gfx.dalal.ui.components.RestoreWidgetsDialog
import ganesh.gfx.dalal.ui.theme.glassLargeTopAppBarColors
import ganesh.gfx.dalal.ui.theme.glassListItemColors
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import ganesh.gfx.dalal.widget.AppShortcutWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: DispatcherViewModel,
    onNavigateToAutoOpen: () -> Unit,
    onNavigateToAutoOpenFiles: () -> Unit,
    onNavigateToAdditionalApps: () -> Unit,
    onNavigateToExcludedApps: () -> Unit,
    onNavigateToDisableApps: () -> Unit,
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
    val appsToDisable by viewModel.preferencesRepository.appsToDisable.collectAsState(
        initial = emptySet()
    )
    val autoOpenRules by viewModel.preferencesRepository.autoOpenRules.collectAsState(
        initial = emptyList()
    )
    val autoOpenFileRules by viewModel.preferencesRepository.autoOpenFileRules.collectAsState(
        initial = emptyList()
    )
    val shizukuForkIntegration by viewModel.preferencesRepository.shizukuForkIntegration.collectAsState(
        initial = false
    )
    val shizukuAuthToken by viewModel.preferencesRepository.shizukuAuthToken.collectAsState(
        initial = ""
    )
    val shizukuPackage by viewModel.preferencesRepository.shizukuPackage.collectAsState(
        initial = ""
    )
    val shizukuStartAction by viewModel.preferencesRepository.shizukuStartAction.collectAsState(
        initial = ""
    )
    val shizukuStopAction by viewModel.preferencesRepository.shizukuStopAction.collectAsState(
        initial = ""
    )
    val shizukuAutoStart by viewModel.preferencesRepository.shizukuAutoStart.collectAsState(
        initial = false
    )
    val shizukuAutoStop by viewModel.preferencesRepository.shizukuAutoStop.collectAsState(
        initial = false
    )
    val autoDisableOnLock by viewModel.preferencesRepository.autoDisableOnLock.collectAsState(
        initial = false
    )
    val autoDisableDelayMinutes by viewModel.preferencesRepository.autoDisableDelayMinutes.collectAsState(
        initial = PreferencesRepository.DEFAULT_AUTO_DISABLE_DELAY_MINUTES
    )
    val widgetApps by viewModel.preferencesRepository.widgetApps.collectAsState(
        initial = emptySet()
    )
    var showAuthTokenDialog by remember { mutableStateOf(false) }
    var showPackageDialog by remember { mutableStateOf(false) }
    var showIntentsDialog by remember { mutableStateOf(false) }
    var showAutoDisableDelayDialog by remember { mutableStateOf(false) }
    var showRestoreWidgetsDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activeWidgetPackages = remember(widgetApps, showRestoreWidgetsDialog) {
        AppShortcutWidgetProvider.getActiveWidgetPackages(context)
    }
    val missingWidgetApps = remember(widgetApps, activeWidgetPackages) {
        (widgetApps - activeWidgetPackages).sorted()
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Service works regardless; notification visibility is optional.
    }

    val setAutoDisableOnLockEnabled: (Boolean) -> Unit = { enabled ->
        if (enabled && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        scope.launch(Dispatchers.IO) {
            viewModel.preferencesRepository.setAutoDisableOnLock(enabled)
        }
        ScreenLockMonitorService.sync(context, enabled)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = viewModel.preferencesRepository.importFromUri(uri)
                if (ok) {
                    val autoDisableEnabled =
                        viewModel.preferencesRepository.autoDisableOnLock.first()
                    ScreenLockMonitorService.sync(context, autoDisableEnabled)
                }
                Toast.makeText(
                    context,
                    if (ok) "Settings restored" else "Invalid backup file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                colors = glassLargeTopAppBarColors(),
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
                colors = glassListItemColors(),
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
                colors = glassListItemColors(),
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

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Start/Stop Integration") },
                supportingContent = { Text("Use thedjchi/Shizuku intents to start and stop Shizuku") },
                leadingContent = {
                    Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null)
                },
                trailingContent = {
                    Switch(
                        checked = shizukuForkIntegration,
                        onCheckedChange = { enabled ->
                            scope.launch(Dispatchers.IO) {
                                viewModel.preferencesRepository.setShizukuForkIntegration(enabled)
                            }
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        scope.launch(Dispatchers.IO) {
                            viewModel.preferencesRepository.setShizukuForkIntegration(!shizukuForkIntegration)
                        }
                    }
            )

            if (shizukuForkIntegration) {
                val canStart = shizukuState is DispatcherViewModel.ShizukuUiState.NotRunning ||
                    shizukuState is DispatcherViewModel.ShizukuUiState.Error
                val canStop = shizukuState is DispatcherViewModel.ShizukuUiState.Ready ||
                    shizukuState is DispatcherViewModel.ShizukuUiState.NoPermission

                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Shizuku Service") },
                    supportingContent = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.startShizuku { ok ->
                                        Toast.makeText(
                                            context,
                                            if (ok) "Start intent sent" else "Failed to send start intent",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = canStart
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                Text("Start")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.stopShizuku { ok ->
                                        Toast.makeText(
                                            context,
                                            if (ok) "Stop intent sent" else "Failed to send stop intent",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = canStop
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null)
                                Text("Stop")
                            }
                        }
                    }
                )

                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Intent Auth Token") },
                    supportingContent = {
                        Text(
                            if (shizukuAuthToken.isBlank()) {
                                "Not set — copy auth token from Shizuku → View intents"
                            } else {
                                "Configured (${shizukuAuthToken.length} chars)"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Key, contentDescription = null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAuthTokenDialog = true }
                )

                val detectedPackage = remember(shizukuPackage, shizukuStartAction, shizukuState) {
                    viewModel.resolveShizukuPackage(shizukuPackage, shizukuStartAction)
                }
                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Shizuku Package") },
                    supportingContent = {
                        Text(
                            when {
                                shizukuPackage.isNotBlank() -> shizukuPackage
                                detectedPackage != null -> "Auto-detected: $detectedPackage"
                                else -> "Not found — tap to set manually"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Apps, contentDescription = null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPackageDialog = true }
                )

                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Intent Actions") },
                    supportingContent = {
                        val startAct = shizukuStartAction.ifBlank { ShizukuManager.DEFAULT_START_ACTION }
                        val stopAct = shizukuStopAction.ifBlank { ShizukuManager.DEFAULT_STOP_ACTION }
                        Text("Start: $startAct\nStop: $stopAct")
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Info, contentDescription = null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showIntentsDialog = true }
                )

                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Auto-start when needed") },
                    supportingContent = { Text("Start Shizuku automatically before enabling a disabled app") },
                    trailingContent = {
                        Switch(
                            checked = shizukuAutoStart,
                            onCheckedChange = { enabled ->
                                scope.launch(Dispatchers.IO) {
                                    viewModel.preferencesRepository.setShizukuAutoStart(enabled)
                                }
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch(Dispatchers.IO) {
                                viewModel.preferencesRepository.setShizukuAutoStart(!shizukuAutoStart)
                            }
                        }
                )

                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Auto-stop after launch") },
                    supportingContent = { Text("Stop Shizuku automatically after enabling and launching an app") },
                    trailingContent = {
                        Switch(
                            checked = shizukuAutoStop,
                            onCheckedChange = { enabled ->
                                scope.launch(Dispatchers.IO) {
                                    viewModel.preferencesRepository.setShizukuAutoStop(enabled)
                                }
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch(Dispatchers.IO) {
                                viewModel.preferencesRepository.setShizukuAutoStop(!shizukuAutoStop)
                            }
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
                colors = glassListItemColors(),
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

            // Home Launcher Section
            val launcherComponent = remember(context) {
                ComponentName(context, LauncherActivity::class.java)
            }
            var launcherEnabled by remember {
                mutableStateOf(
                    context.packageManager.getComponentEnabledSetting(launcherComponent) !=
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                )
            }

            Text(
                text = "Home Launcher",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Enable Dalal Launcher") },
                supportingContent = { Text("Show Dalal Launcher in system default Home app picker") },
                leadingContent = {
                    Icon(Icons.Outlined.Home, contentDescription = null)
                },
                trailingContent = {
                    Switch(
                        checked = launcherEnabled,
                        onCheckedChange = { enabled ->
                            launcherEnabled = enabled
                            context.packageManager.setComponentEnabledSetting(
                                launcherComponent,
                                if (enabled) {
                                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                                } else {
                                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                                },
                                PackageManager.DONT_KILL_APP
                            )
                        }
                    )
                }
            )

            if (launcherEnabled) {
                ListItem(
                    colors = glassListItemColors(),
                    headlineContent = { Text("Set as Default Launcher") },
                    supportingContent = { Text("Open Android Home app settings") },
                    leadingContent = {
                        Icon(Icons.Outlined.Apps, contentDescription = null)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                )

                ListItem(
                    colors = glassListItemColors(),
                    headlineContent = { Text("Open Dalal Launcher") },
                    supportingContent = { Text("Preview blurred home screen and app drawer") },
                    leadingContent = {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        context.startActivity(Intent(context, LauncherActivity::class.java))
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Screen OCR Assistant Section
            val assistantServiceComponent = remember(context) {
                ComponentName(context, OcrVoiceInteractionService::class.java)
            }
            val assistantActivityComponent = remember(context) {
                ComponentName(context, OcrAssistActivity::class.java)
            }
            var assistantEnabled by remember {
                mutableStateOf(
                    context.packageManager.getComponentEnabledSetting(assistantServiceComponent) !=
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                )
            }

            Text(
                text = "Screen OCR Assistant",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Enable Screen OCR Assistant") },
                supportingContent = { Text("Register Dalal as a Digital Assistant to OCR screen on shortcut") },
                leadingContent = {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null)
                },
                trailingContent = {
                    Switch(
                        checked = assistantEnabled,
                        onCheckedChange = { enabled ->
                            assistantEnabled = enabled
                            val newState = if (enabled) {
                                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            } else {
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            }
                            context.packageManager.setComponentEnabledSetting(
                                assistantServiceComponent,
                                newState,
                                PackageManager.DONT_KILL_APP
                            )
                            context.packageManager.setComponentEnabledSetting(
                                assistantActivityComponent,
                                newState,
                                PackageManager.DONT_KILL_APP
                            )
                        }
                    )
                }
            )

            if (assistantEnabled) {
                ListItem(
                    colors = glassListItemColors(),
                    headlineContent = { Text("Set as Default Assistant") },
                    supportingContent = { Text("Open Android Digital Assistant settings (enable Use screenshot)") },
                    leadingContent = {
                        Icon(Icons.Outlined.Apps, contentDescription = null)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        openAssistantSettings(context)
                    }
                )

                ListItem(
                    colors = glassListItemColors(),
                    headlineContent = { Text("Test Screen OCR") },
                    supportingContent = { Text("Pick an image to test on-device text recognition") },
                    leadingContent = {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        context.startActivity(Intent(context, OcrAssistActivity::class.java))
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Dispatcher Section
            Text(
                text = "Dispatcher",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                colors = glassListItemColors(),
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
                colors = glassListItemColors(),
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
                colors = glassListItemColors(),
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
                colors = glassListItemColors(),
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

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Disable Apps") },
                supportingContent = {
                    val count = appsToDisable.size
                    Text(
                        if (count == 0) {
                            "Select apps to disable on demand via Shizuku"
                        } else {
                            "$count ${if (count == 1) "app" else "apps"} selected to disable"
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Outlined.PauseCircle, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToDisableApps)
            )

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Auto-disable on lock") },
                supportingContent = {
                    Text("Automatically disable selected apps after screen is locked")
                },
                leadingContent = {
                    Icon(Icons.Outlined.Lock, contentDescription = null)
                },
                trailingContent = {
                    Switch(
                        checked = autoDisableOnLock,
                        onCheckedChange = setAutoDisableOnLockEnabled
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { setAutoDisableOnLockEnabled(!autoDisableOnLock) }
            )

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Auto-disable delay") },
                supportingContent = {
                    val unit = if (autoDisableDelayMinutes == 1) "minute" else "minutes"
                    Text("Wait $autoDisableDelayMinutes $unit after screen locks")
                },
                leadingContent = {
                    Icon(Icons.Outlined.Timer, contentDescription = null)
                },
                trailingContent = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAutoDisableDelayDialog = true }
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
                colors = glassListItemColors(),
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

            if (missingWidgetApps.isNotEmpty()) {
                val count = missingWidgetApps.size
                ListItem(
                colors = glassListItemColors(),
                    headlineContent = { Text("Restore Home Widgets") },
                    supportingContent = {
                        Text("$count backed-up ${if (count == 1) "widget" else "widgets"} not on home screen")
                    },
                    leadingContent = {
                        Icon(Icons.Outlined.Widgets, contentDescription = null)
                    },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRestoreWidgetsDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // About Section
            Text(
                text = "About",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )

            ListItem(
                colors = glassListItemColors(),
                headlineContent = { Text("Dalal — Link Dispatcher") },
                supportingContent = { Text("Enable disabled apps to handle incoming links via Shizuku.") },
                leadingContent = {
                    Icon(Icons.Outlined.Info, contentDescription = null)
                }
            )

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showAuthTokenDialog) {
        var tokenInput by remember(shizukuAuthToken) { mutableStateOf(shizukuAuthToken) }
        AlertDialog(
            onDismissRequest = { showAuthTokenDialog = false },
            title = { Text("Shizuku Auth Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Copy the auth extra value from thedjchi/Shizuku → View intents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("auth") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            viewModel.preferencesRepository.setShizukuAuthToken(tokenInput)
                        }
                        showAuthTokenDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAuthTokenDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPackageDialog) {
        var pkgInput by remember(shizukuPackage) { mutableStateOf(shizukuPackage) }
        AlertDialog(
            onDismissRequest = { showPackageDialog = false },
            title = { Text("Shizuku Package") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Leave blank to auto-detect hidden or standard Shizuku package.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pkgInput,
                        onValueChange = { pkgInput = it },
                        label = { Text("Package name") },
                        placeholder = { Text("moe.shizuku.privileged.api") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            viewModel.preferencesRepository.setShizukuPackage(pkgInput)
                        }
                        viewModel.refreshShizukuState()
                        showPackageDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPackageDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showIntentsDialog) {
        var startInput by remember(shizukuStartAction) { mutableStateOf(shizukuStartAction) }
        var stopInput by remember(shizukuStopAction) { mutableStateOf(shizukuStopAction) }
        AlertDialog(
            onDismissRequest = { showIntentsDialog = false },
            title = { Text("Intent Actions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Leave blank to use default Shizuku actions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = startInput,
                        onValueChange = { startInput = it },
                        label = { Text("Start Action") },
                        placeholder = { Text(ShizukuManager.DEFAULT_START_ACTION) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = stopInput,
                        onValueChange = { stopInput = it },
                        label = { Text("Stop Action") },
                        placeholder = { Text(ShizukuManager.DEFAULT_STOP_ACTION) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            viewModel.preferencesRepository.setShizukuStartAction(startInput)
                            viewModel.preferencesRepository.setShizukuStopAction(stopInput)
                        }
                        showIntentsDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showIntentsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAutoDisableDelayDialog) {
        var minutesInput by remember(autoDisableDelayMinutes) {
            mutableStateOf(autoDisableDelayMinutes.toString())
        }
        val parsedMinutes = minutesInput.trim().toIntOrNull()
        val isValid = parsedMinutes != null && parsedMinutes in 1..1440
        val presets = listOf(1, 2, 5, 10, 15, 30)

        AlertDialog(
            onDismissRequest = { showAutoDisableDelayDialog = false },
            title = { Text("Auto-disable delay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Time to wait after screen locks before disabling selected apps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = parsedMinutes == preset,
                                onClick = { minutesInput = preset.toString() },
                                label = { Text("${preset}m") }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = minutesInput,
                        onValueChange = { input ->
                            minutesInput = input.filter { it.isDigit() }
                        },
                        label = { Text("Minutes (1–1440)") },
                        singleLine = true,
                        isError = minutesInput.isNotEmpty() && !isValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = isValid,
                    onClick = {
                        val minutes = parsedMinutes ?: return@TextButton
                        scope.launch(Dispatchers.IO) {
                            viewModel.preferencesRepository.setAutoDisableDelayMinutes(minutes)
                        }
                        showAutoDisableDelayDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAutoDisableDelayDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showRestoreWidgetsDialog && missingWidgetApps.isNotEmpty()) {
        RestoreWidgetsDialog(
            missingPackages = missingWidgetApps,
            appRepository = viewModel.appRepository,
            onRemovePackage = { pkg ->
                scope.launch(Dispatchers.IO) {
                    viewModel.preferencesRepository.removeWidgetApp(pkg)
                }
            },
            onDismiss = { showRestoreWidgetsDialog = false }
        )
    }
}
