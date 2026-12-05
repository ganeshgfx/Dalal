package ganesh.gfx.dalal.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.domain.model.AutoOpenFileRule
import ganesh.gfx.dalal.domain.model.FileMatchType
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.ui.components.LazyAppIcon
import ganesh.gfx.dalal.ui.theme.glassLargeTopAppBarColors
import ganesh.gfx.dalal.ui.theme.glassListItemColors
import ganesh.gfx.dalal.ui.viewmodel.DispatcherViewModel
import kotlinx.coroutines.launch

private data class FileRuleEditorDraft(
    val extensionSuggestion: String,
    val mimeTypeSuggestion: String,
    val initialMatchType: FileMatchType,
    val initialPackageName: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoOpenFilesScreen(
    viewModel: DispatcherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val rules by viewModel.preferencesRepository.autoOpenFileRules.collectAsState(initial = emptyList())
    val recentFiles by viewModel.preferencesRepository.recentFiles.collectAsState(initial = emptyList())
    var apps by remember { mutableStateOf<List<InstalledApp>?>(null) }
    var editorDraft by remember { mutableStateOf<FileRuleEditorDraft?>(null) }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(Unit) {
        apps = viewModel.appRepository.getEnabledApps(includeDisabled = true)
    }

    val appsByPackage = remember(apps) {
        apps?.associateBy { it.packageName }.orEmpty()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            LargeTopAppBar(
                title = { Text("Auto-Open Files") },
                colors = glassLargeTopAppBarColors(),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editorDraft = FileRuleEditorDraft(
                        extensionSuggestion = "",
                        mimeTypeSuggestion = "",
                        initialMatchType = FileMatchType.EXTENSION
                    )
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Rule")
            }
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item(key = "__rules_header__") {
                Text(
                    text = "Configured Rules",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (rules.isEmpty()) {
                item(key = "__rules_empty__") {
                    Text(
                        text = "No rules yet. Tap + to add one or pick from opened files below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(
                    items = rules,
                    key = { "file_rule_${it.matchType.name}_${it.pattern}" }
                ) { rule ->
                    val targetApp = appsByPackage[rule.packageName]
                    val typeLabel = if (rule.matchType == FileMatchType.EXTENSION) "Extension" else "MIME Type"
                    val displayPattern = if (rule.matchType == FileMatchType.EXTENSION) {
                        ".${rule.pattern}"
                    } else {
                        rule.pattern
                    }
                    ListItem(
                        headlineContent = {
                            Text(
                                text = displayPattern,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                text = "$typeLabel · ${targetApp?.appName ?: rule.packageName}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingContent = {
                            if (targetApp != null) {
                                LazyAppIcon(
                                    packageName = targetApp.packageName,
                                    appRepository = viewModel.appRepository,
                                    modifier = Modifier.size(40.dp)
                                )
                            } else {
                                Icon(Icons.Outlined.Description, contentDescription = null)
                            }
                        },
                        trailingContent = {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        viewModel.preferencesRepository.removeAutoOpenFileRule(rule)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Remove rule"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editorDraft = FileRuleEditorDraft(
                                    extensionSuggestion = rule.pattern,
                                    mimeTypeSuggestion = rule.pattern,
                                    initialMatchType = rule.matchType,
                                    initialPackageName = rule.packageName
                                )
                            }
                    )
                }
            }

            item(key = "__divider__") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            }

            item(key = "__recent_header__") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Opened Files",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (recentFiles.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    viewModel.preferencesRepository.clearRecentFiles()
                                }
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }

            if (recentFiles.isEmpty()) {
                item(key = "__recent_empty__") {
                    Text(
                        text = "Files you open with Dalal will appear here to set a default.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(
                    items = recentFiles,
                    key = { "recent_file_${it.dedupKey}" }
                ) { entry ->
                    val headline = entry.extension.takeIf { it.isNotEmpty() }?.let { ".$it" }
                        ?: entry.mimeType.ifEmpty { entry.displayName }
                    val supporting = listOfNotNull(
                        entry.displayName.takeIf { it.isNotEmpty() },
                        entry.mimeType.takeIf { it.isNotEmpty() }
                    ).joinToString(" · ")

                    ListItem(
                        headlineContent = {
                            Text(
                                text = headline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = if (supporting.isNotEmpty()) {
                            {
                                Text(
                                    text = supporting,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else null,
                        trailingContent = {
                            TextButton(
                                onClick = {
                                    editorDraft = FileRuleEditorDraft(
                                        extensionSuggestion = entry.extension,
                                        mimeTypeSuggestion = entry.mimeType,
                                        initialMatchType = if (entry.extension.isNotEmpty()) {
                                            FileMatchType.EXTENSION
                                        } else {
                                            FileMatchType.MIME_TYPE
                                        }
                                    )
                                }
                            ) {
                                Text("Set Default")
                            }
                        }
                    )
                }
            }

            item(key = "__bottom_spacer__") {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

    val draft = editorDraft
    if (draft != null) {
        AutoOpenFileRuleEditorDialog(
            draft = draft,
            apps = apps,
            appRepository = viewModel.appRepository,
            onSave = { rule ->
                scope.launch {
                    viewModel.preferencesRepository.saveAutoOpenFileRule(rule)
                }
                editorDraft = null
            },
            onDismiss = { editorDraft = null }
        )
    }
}

@Composable
private fun AutoOpenFileRuleEditorDialog(
    draft: FileRuleEditorDraft,
    apps: List<InstalledApp>?,
    appRepository: AppRepository,
    onSave: (AutoOpenFileRule) -> Unit,
    onDismiss: () -> Unit
) {
    var matchType by remember(draft) { mutableStateOf(draft.initialMatchType) }
    var pattern by remember(draft) {
        mutableStateOf(
            if (draft.initialMatchType == FileMatchType.EXTENSION) {
                draft.extensionSuggestion
            } else {
                draft.mimeTypeSuggestion
            }
        )
    }
    var appQuery by remember { mutableStateOf("") }

    val filteredApps = remember(apps, appQuery, draft.initialPackageName) {
        val list = apps ?: return@remember emptyList()
        val matching = if (appQuery.isBlank()) {
            list
        } else {
            list.filter {
                it.appName.contains(appQuery, ignoreCase = true) ||
                    it.packageName.contains(appQuery, ignoreCase = true)
            }
        }
        matching.sortedWith(
            compareByDescending<InstalledApp> { it.packageName == draft.initialPackageName }
                .thenBy { it.appName.lowercase() }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Auto-Open App") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        selected = matchType == FileMatchType.EXTENSION,
                        onClick = {
                            if (matchType != FileMatchType.EXTENSION) {
                                matchType = FileMatchType.EXTENSION
                                if (draft.extensionSuggestion.isNotEmpty() && pattern == draft.mimeTypeSuggestion) {
                                    pattern = draft.extensionSuggestion
                                }
                            }
                        },
                        label = { Text("Extension") }
                    )
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        selected = matchType == FileMatchType.MIME_TYPE,
                        onClick = {
                            if (matchType != FileMatchType.MIME_TYPE) {
                                matchType = FileMatchType.MIME_TYPE
                                if (draft.mimeTypeSuggestion.isNotEmpty() && pattern == draft.extensionSuggestion) {
                                    pattern = draft.mimeTypeSuggestion
                                }
                            }
                        },
                        label = { Text("MIME Type") }
                    )
                }

                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = {
                        Text(
                            if (matchType == FileMatchType.EXTENSION) {
                                "Extension (e.g. pdf)"
                            } else {
                                "MIME type (e.g. application/pdf or image/*)"
                            }
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                )

                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    placeholder = { Text("Search target app") },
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
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isCurrent = app.packageName == draft.initialPackageName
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
                                    LazyAppIcon(
                                        packageName = app.packageName,
                                        appRepository = appRepository,
                                        modifier = Modifier.size(36.dp)
                                    )
                                },
                                trailingContent = if (isCurrent) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = pattern.isNotBlank()) {
                                        onSave(
                                            AutoOpenFileRule(
                                                pattern = pattern.trim(),
                                                matchType = matchType,
                                                packageName = app.packageName
                                            )
                                        )
                                    }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
