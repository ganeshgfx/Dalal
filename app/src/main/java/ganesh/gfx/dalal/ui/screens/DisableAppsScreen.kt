package ganesh.gfx.dalal.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.domain.FuzzySearch
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.receiver.AppShortcutHelper
import ganesh.gfx.dalal.ui.components.LazyAppIcon
import ganesh.gfx.dalal.ui.components.PermissionStatus
import ganesh.gfx.dalal.ui.components.RestoreWidgetsDialog
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.theme.glassListItemColors
import ganesh.gfx.dalal.ui.theme.glassTopAppBarColors
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import ganesh.gfx.dalal.widget.AppShortcutWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisableAppsScreen(
    viewModel: DispatcherViewModel,
    onBack: (() -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    initialSelecting: Boolean = false
) {
    var isSelectingApps by rememberSaveable { mutableStateOf(initialSelecting) }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = isSelectingApps || isSearching || onBack != null) {
        if (isSearching) {
            isSearching = false
            query = ""
        } else if (isSelectingApps && !initialSelecting) {
            isSelectingApps = false
        } else {
            onBack?.invoke()
        }
    }

    val shizukuState by viewModel.shizukuUiState.collectAsState()
    val homeHintDismissed by viewModel.preferencesRepository.homeHintDismissed.collectAsState(
        initial = true
    )
    val selectedPackages by viewModel.preferencesRepository.appsToDisable.collectAsState(
        initial = emptySet()
    )
    val widgetApps by viewModel.preferencesRepository.widgetApps.collectAsState(
        initial = emptySet()
    )
    val disableState by viewModel.disableAppsState.collectAsState()
    val lastLaunchedApp by viewModel.lastLaunchedApp.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var menuApp by remember { mutableStateOf<InstalledApp?>(null) }
    var showRestoreWidgetsDialog by remember { mutableStateOf(false) }
    var activeWidgetPackages by remember {
        mutableStateOf(AppShortcutWidgetProvider.getActiveWidgetPackages(context))
    }
    val missingWidgetApps = remember(widgetApps, activeWidgetPackages) {
        (widgetApps - activeWidgetPackages).sorted()
    }
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    suspend fun reloadApps() {
        val loaded = viewModel.appRepository.getEnabledApps(
            includeDisabled = true,
            includeLinkHandlers = true
        )
        apps = loaded
        viewModel.syncDisabledApps(
            loaded.filter { !it.isEnabled }.mapTo(mutableSetOf()) { it.packageName }
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                activeWidgetPackages = AppShortcutWidgetProvider.getActiveWidgetPackages(context)
                scope.launch { reloadApps() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
            reloadApps()
        }
    }

    // Don't include selectedPackages in the remember key — selection changes should not
    // trigger a full re-filter and re-sort of potentially hundreds of apps.
    // The list is sorted by name only; checked state is read inline per-item (cheap set lookup).
    val pickerApps = remember(apps, query, isSelectingApps) {
        if (!isSelectingApps) return@remember emptyList()
        val list = apps ?: return@remember emptyList<InstalledApp>()
        if (query.isBlank()) {
            list.sortedBy { it.appName.lowercase() }
        } else {
            list.mapNotNull { app -> FuzzySearch.scoreApp(query, app)?.let { app to it } }
                .sortedWith(
                    compareByDescending<Pair<InstalledApp, Int>> { it.second }
                        .thenBy { it.first.appName.lowercase() }
                )
                .map { it.first }
        }
    }

    val selectedApps = remember(apps, selectedPackages, lastLaunchedApp, isSelectingApps) {
        if (isSelectingApps) return@remember emptyList()
        val list = apps ?: return@remember emptyList()
        val lastPkg = lastLaunchedApp?.packageName
        list.filter { !it.isEnabled || it.packageName in selectedPackages || it.packageName == lastPkg }
            .sortedWith(
                compareByDescending<InstalledApp> { it.isEnabled }
                    .thenBy { it.appName.lowercase() }
            )
    }

    val filteredSelectedApps = remember(selectedApps, query) {
        if (query.isBlank()) {
            selectedApps
        } else {
            selectedApps.mapNotNull { app -> FuzzySearch.scoreApp(query, app)?.let { app to it } }
                .sortedWith(
                    compareByDescending<Pair<InstalledApp, Int>> { it.second }
                        .thenByDescending { it.first.isEnabled }
                        .thenBy { it.first.appName.lowercase() }
                )
                .map { it.first }
        }
    }

    val onToggleApp = remember(viewModel) { viewModel::toggleAppToDisable }
    val onLaunchApp = remember(viewModel) { viewModel::launchManagedApp }

    val enabledSelectedCount = remember(selectedApps) {
        selectedApps.count { it.isEnabled }
    }
    val isBusy = disableState is DispatcherViewModel.DisableAppsState.Disabling ||
        disableState is DispatcherViewModel.DisableAppsState.Enabling

    val activeLastLaunched = remember(lastLaunchedApp, selectedApps) {
        val last = lastLaunchedApp ?: return@remember null
        selectedApps.firstOrNull { it.packageName == last.packageName && it.isEnabled }
    }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSelectingApps) {
        scrollBehavior.state.heightOffset = 0f
        isSearching = false
        query = ""
    }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            scrollBehavior.state.heightOffset = 0f
            searchFocusRequester.requestFocus()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            val homeTitle = if (onNavigateToSettings != null) "Dalal" else "Disable Apps"
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = glassTopAppBarColors(),
                title = {
                    if (!isSelectingApps && isSearching) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search apps") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    } else {
                        Text(if (isSelectingApps) "Select Apps" else homeTitle)
                    }
                },
                navigationIcon = {
                    if (isSearching || isSelectingApps || onBack != null) {
                        IconButton(
                            onClick = {
                                if (isSearching) {
                                    isSearching = false
                                    query = ""
                                } else if (isSelectingApps && !initialSelecting) {
                                    isSelectingApps = false
                                } else {
                                    onBack?.invoke()
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (isSelectingApps) {
                        TextButton(
                            onClick = {
                                if (initialSelecting) onBack?.invoke() else isSelectingApps = false
                            }
                        ) {
                            Text("Done")
                        }
                    } else if (isSearching) {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    } else {
                        if (selectedApps.isNotEmpty()) {
                            IconButton(onClick = { isSearching = true }) {
                                Icon(Icons.Default.Search, contentDescription = "Search apps")
                            }
                        }
                        IconButton(onClick = { isSelectingApps = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Select apps")
                        }
                        if (onNavigateToSettings != null) {
                            IconButton(onClick = onNavigateToSettings) {
                                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectingApps && enabledSelectedCount > 0) {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (!isBusy) {
                            viewModel.disableSelectedApps()
                        }
                    },
                    icon = { Icon(Icons.Outlined.PauseCircle, contentDescription = null) },
                    text = {
                        Text(
                            if (isBusy) "Working…" else "Disable All ($enabledSelectedCount)"
                        )
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isSelectingApps) {
                Text(
                    text = "Choose apps to add to your Disable Apps list.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )

                AppSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )

                if (apps == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (pickerApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(
                            items = pickerApps,
                            key = { it.packageName },
                            contentType = { "picker_app" }
                        ) { app ->
                            val isSelected = app.packageName in selectedPackages
                            PickerAppRow(
                                app = app,
                                appRepository = viewModel.appRepository,
                                isSelected = isSelected,
                                onToggle = onToggleApp
                            )
                        }
                    }
                }
            } else {
                if (onNavigateToSettings != null) {
                    PermissionStatus(
                        state = shizukuState,
                        onRequestPermission = { viewModel.requestShizukuPermission() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                if (!homeHintDismissed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tap an app to enable and open it. Long-press to add a home screen shortcut.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                scope.launch {
                                    viewModel.preferencesRepository.dismissHomeHint()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                when (val state = disableState) {
                    is DispatcherViewModel.DisableAppsState.Enabling -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Enabling and opening ${state.appName}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    is DispatcherViewModel.DisableAppsState.Disabling -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { state.current.toFloat() / state.total.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Disabling ${state.current} of ${state.total}: ${state.appName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                    else -> Unit
                }

                if (missingWidgetApps.isNotEmpty() && !isBusy) {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tint = MaterialTheme.colorScheme.tertiaryContainer,
                        alpha = 0.68f,
                        fallbackAlpha = 0.90f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                val count = missingWidgetApps.size
                                Text(
                                    text = "Restore $count home ${if (count == 1) "widget" else "widgets"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Backed-up 1x1 widgets ready to re-pin",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Button(onClick = { showRestoreWidgetsDialog = true }) {
                                Text("Restore")
                            }
                        }
                    }
                }

                if (activeLastLaunched != null && !isBusy) {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tint = MaterialTheme.colorScheme.secondaryContainer,
                        alpha = 0.68f,
                        fallbackAlpha = 0.90f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Done using ${activeLastLaunched.appName}?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Disable it again to save resources",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { viewModel.clearLastLaunchedApp() }) {
                                    Text("Keep")
                                }
                                Button(onClick = { viewModel.disableSingleApp(activeLastLaunched) }) {
                                    Text("Disable")
                                }
                            }
                        }
                    }
                }

                if (apps == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (selectedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No apps added yet",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FilledTonalButton(onClick = { isSelectingApps = true }) {
                                Text("Select Apps")
                            }
                        }
                    }
                } else if (filteredSelectedApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching apps",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(4),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = filteredSelectedApps,
                            key = { it.packageName },
                            contentType = { "grid_app" }
                        ) { app ->
                            DisableAppGridTile(
                                app = app,
                                appRepository = viewModel.appRepository,
                                enabled = !isBusy,
                                onLaunch = onLaunchApp,
                                onLongPress = { menuApp = it }
                            )
                        }
                    }
                }
            }
        }
    }

    val selectedMenuApp = menuApp
    if (selectedMenuApp != null) {
        AlertDialog(
            onDismissRequest = { menuApp = null },
            title = { Text(selectedMenuApp.appName) },
            text = {
                Column {
                    ListItem(
                        colors = glassListItemColors(),
                        headlineContent = { Text("Open app") },
                        leadingContent = {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                menuApp = null
                                onLaunchApp(selectedMenuApp)
                            }
                    )
                    ListItem(
                        colors = glassListItemColors(),
                        headlineContent = { Text("Add to Home screen") },
                        supportingContent = { Text("Create shortcut that enables & opens app") },
                        leadingContent = {
                            Icon(Icons.Outlined.AddToHomeScreen, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val target = selectedMenuApp
                                menuApp = null
                                val ok = AppShortcutHelper.pinAppShortcut(context, target)
                                if (!ok) {
                                    Toast.makeText(
                                        context,
                                        "Launcher does not support pinned shortcuts",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                    )
                    ListItem(
                        colors = glassListItemColors(),
                        headlineContent = { Text("Add 1x1 widget") },
                        supportingContent = { Text("Home screen icon without shortcut badge") },
                        leadingContent = {
                            Icon(Icons.Outlined.Widgets, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val target = selectedMenuApp
                                menuApp = null
                                val ok = AppShortcutWidgetProvider.requestPinWidget(
                                    context,
                                    target.packageName
                                )
                                if (!ok) {
                                    Toast.makeText(
                                        context,
                                        "Launcher does not support pinning widgets",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                    )
                    if (selectedMenuApp.isEnabled) {
                        ListItem(
                            colors = glassListItemColors(),
                            headlineContent = { Text("Disable now") },
                            leadingContent = {
                                Icon(Icons.Outlined.PauseCircle, contentDescription = null)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    menuApp = null
                                    viewModel.disableSingleApp(selectedMenuApp)
                                }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuApp = null }) {
                    Text("Close")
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
            onDismiss = {
                activeWidgetPackages = AppShortcutWidgetProvider.getActiveWidgetPackages(context)
                showRestoreWidgetsDialog = false
            }
        )
    }
}

private val TileShape = RoundedCornerShape(16.dp)

@Composable
private fun PickerAppRow(
    app: InstalledApp,
    appRepository: AppRepository,
    isSelected: Boolean,
    onToggle: (String) -> Unit
) {
    val statusLabel = if (app.isEnabled) "Enabled" else "Disabled"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(app.packageName) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyAppIcon(
            packageName = app.packageName,
            appRepository = appRepository,
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${app.packageName} • $statusLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggle(app.packageName) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DisableAppGridTile(
    app: InstalledApp,
    appRepository: AppRepository,
    enabled: Boolean,
    onLaunch: (InstalledApp) -> Unit,
    onLongPress: (InstalledApp) -> Unit
) {
    val bgColor = if (app.isEnabled) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = bgColor, shape = TileShape)
            .combinedClickable(
                enabled = enabled,
                interactionSource = null,
                indication = null,
                onClick = { onLaunch(app) },
                onLongClick = { onLongPress(app) }
            )
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LazyAppIcon(
            packageName = app.packageName,
            appRepository = appRepository,
            alpha = if (app.isEnabled) 1f else 0.5f,
            modifier = Modifier.size(52.dp)
        )
        Text(
            text = app.appName,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
            color = if (app.isEnabled)
                MaterialTheme.colorScheme.onSurface
            else
                MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search apps") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
    )
}
