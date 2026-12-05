package ganesh.gfx.dalal.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.ui.components.ExpandableSectionHeader
import ganesh.gfx.dalal.ui.components.LazyAppIcon
import ganesh.gfx.dalal.ui.theme.glassLargeTopAppBarColors
import ganesh.gfx.dalal.ui.theme.glassListItemColors
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import kotlinx.coroutines.launch

@Composable
fun AdditionalAppsScreen(
    viewModel: DispatcherViewModel,
    onBack: () -> Unit
) {
    val selectedPackages by viewModel.preferencesRepository.additionalApps.collectAsState(
        initial = emptySet()
    )
    val pinnedPackages by viewModel.preferencesRepository.pinnedApps.collectAsState(
        initial = emptySet()
    )
    val scope = rememberCoroutineScope()

    AppPickerScreen(
        title = "Additional Enabled Apps",
        description = "Selected apps appear in the link sheet only if they support the opened link.",
        emptyText = "No matching enabled apps",
        selectedPackages = selectedPackages,
        pinnedPackages = pinnedPackages,
        appRepository = viewModel.appRepository,
        loadApps = {
            viewModel.appRepository.getEnabledApps(
                includeLinkHandlers = true,
                includeAll = true
            )
        },
        onToggleApp = { pkg ->
            scope.launch {
                viewModel.preferencesRepository.toggleAdditionalApp(pkg)
            }
        },
        onLongClickApp = { pkg ->
            scope.launch {
                viewModel.preferencesRepository.togglePinnedApp(pkg)
            }
        },
        onBack = onBack
    )
}

@Composable
fun ExcludedAppsScreen(
    viewModel: DispatcherViewModel,
    onBack: () -> Unit
) {
    val selectedPackages by viewModel.preferencesRepository.excludedApps.collectAsState(
        initial = emptySet()
    )
    val scope = rememberCoroutineScope()

    AppPickerScreen(
        title = "Excluded Apps",
        description = "Selected apps are hidden from the link sheet even if they support the link.",
        emptyText = "No matching apps",
        selectedPackages = selectedPackages,
        appRepository = viewModel.appRepository,
        loadApps = { viewModel.appRepository.getEnabledApps(includeDisabled = true, includeLinkHandlers = true) },
        onToggleApp = { pkg ->
            scope.launch {
                viewModel.preferencesRepository.toggleExcludedApp(pkg)
            }
        },
        onBack = onBack
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerScreen(
    title: String,
    description: String,
    emptyText: String,
    selectedPackages: Set<String>,
    pinnedPackages: Set<String> = emptySet(),
    appRepository: AppRepository,
    loadApps: suspend () -> List<InstalledApp>,
    onToggleApp: (String) -> Unit,
    onLongClickApp: ((String) -> Unit)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var query by remember { mutableStateOf("") }
    var pinnedExpanded by remember { mutableStateOf(true) }
    var supportedExpanded by remember { mutableStateOf(true) }
    var userAppsExpanded by remember { mutableStateOf(true) }
    var systemAppsExpanded by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(Unit) {
        apps = loadApps()
    }

    // Don't include selectedPackages in the remember key — selection changes should not
    // trigger a full re-filter and re-sort of potentially hundreds of apps.
    // The list is sorted by name only; checked state is read inline per-item (cheap set lookup).
    val filteredApps = remember(apps, query) {
        val list = apps ?: return@remember emptyList<InstalledApp>()
        if (query.isBlank()) {
            list
        } else {
            list.filter {
                it.appName.contains(query, ignoreCase = true) ||
                        it.packageName.contains(query, ignoreCase = true)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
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
        ) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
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
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val view = LocalView.current
                val pinnedApps = filteredApps.filter { it.packageName in pinnedPackages }
                val supportedApps = filteredApps.filter { it.packageName !in pinnedPackages && it.isSupported }
                val userApps = filteredApps.filter { it.packageName !in pinnedPackages && !it.isSupported && !it.isSystemApp }
                val systemApps = filteredApps.filter { it.packageName !in pinnedPackages && !it.isSupported && it.isSystemApp }
                val showSections = pinnedApps.isNotEmpty() || userApps.isNotEmpty() || systemApps.isNotEmpty()
                val isSearching = query.isNotBlank()

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (!showSections) {
                        items(filteredApps, key = { it.packageName }, contentType = { "app" }) { app ->
                            AppPickerRow(
                                app = app,
                                isSelected = app.packageName in selectedPackages,
                                appRepository = appRepository,
                                onToggle = { onToggleApp(app.packageName) },
                                onLongClick = onLongClickApp?.let { callback ->
                                    {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        callback(app.packageName)
                                    }
                                }
                            )
                        }
                    } else {
                        val sections = listOf(
                            Triple("Pinned apps", pinnedApps, pinnedExpanded || isSearching) to {
                                pinnedExpanded = !pinnedExpanded
                            },
                            Triple("Supported apps", supportedApps, supportedExpanded || isSearching) to {
                                supportedExpanded = !supportedExpanded
                            },
                            Triple("User installed apps", userApps, userAppsExpanded || isSearching) to {
                                userAppsExpanded = !userAppsExpanded
                            },
                            Triple("System apps", systemApps, systemAppsExpanded || isSearching) to {
                                systemAppsExpanded = !systemAppsExpanded
                            }
                        ).filter { it.first.second.isNotEmpty() }

                        sections.forEach { (data, onToggle) ->
                            val (sectionTitle, sectionApps, isExpanded) = data
                            item(key = "__header_$sectionTitle", contentType = "header") {
                                ExpandableSectionHeader(
                                    title = sectionTitle,
                                    count = sectionApps.size,
                                    expanded = isExpanded,
                                    onToggle = onToggle,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                            if (isExpanded) {
                                items(sectionApps, key = { it.packageName }, contentType = { "app" }) { app ->
                                    AppPickerRow(
                                        app = app,
                                        isSelected = app.packageName in selectedPackages,
                                        appRepository = appRepository,
                                        onToggle = { onToggleApp(app.packageName) },
                                        onLongClick = onLongClickApp?.let { callback ->
                                            {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                callback(app.packageName)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppPickerRow(
    app: InstalledApp,
    isSelected: Boolean,
    appRepository: AppRepository,
    onToggle: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    ListItem(
        colors = glassListItemColors(),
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
            LazyAppIcon(
                packageName = app.packageName,
                appRepository = appRepository,
                modifier = Modifier.size(40.dp)
            )
        },
        trailingContent = {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() }
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onToggle,
                onLongClick = onLongClick
            )
    )
}
