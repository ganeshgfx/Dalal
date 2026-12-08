package ganesh.gfx.dalal.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.domain.model.OpenWithMode
import ganesh.gfx.dalal.ui.components.AppGridItem
import ganesh.gfx.dalal.ui.components.AutoOpeningOverlay
import ganesh.gfx.dalal.ui.components.ExpandableSectionHeader
import ganesh.gfx.dalal.ui.components.LoadingIndicator
import ganesh.gfx.dalal.ui.components.ShowAllAppsGridItem
import ganesh.gfx.dalal.ui.components.categorizedAppSections
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.theme.WindowBlurEffect
import ganesh.gfx.dalal.ui.theme.rememberCrossWindowBlurEnabled
import ganesh.gfx.dalal.ui.viewmodel.OpenWithViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenWithScreen(
    viewModel: OpenWithViewModel,
    incomingFile: IncomingFile,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val showAllApps by viewModel.showAllApps.collectAsState()
    val pinnedPackages by viewModel.preferencesRepository.pinnedApps.collectAsState(initial = emptySet())
    var pinnedExpanded by remember { mutableStateOf(true) }
    var supportedExpanded by remember { mutableStateOf(true) }
    var userAppsExpanded by remember { mutableStateOf(true) }
    var systemAppsExpanded by remember { mutableStateOf(false) }
    val view = LocalView.current

    key(incomingFile) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        val gridState = rememberLazyGridState()

        LaunchedEffect(sheetState) {
            snapshotFlow { sheetState.currentValue }
                .distinctUntilChanged()
                .drop(1)
                .collect { value ->
                    if (value == SheetValue.Expanded || value == SheetValue.PartiallyExpanded) {
                        view.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
                    }
                }
        }

        LaunchedEffect(gridState) {
            snapshotFlow { gridState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
                }
        }

        when (val currentState = uiState) {
            is OpenWithViewModel.UiState.CheckingRule -> Unit
            is OpenWithViewModel.UiState.AutoOpening -> {
                AutoOpeningOverlay(app = currentState.app)
            }
            is OpenWithViewModel.UiState.LaunchSuccess -> {
                LaunchedEffect(Unit) {
                    onDismiss()
                }
            }
            else -> {
        WindowBlurEffect(enabled = true, blurBehindRadius = 64)
        val blurEnabled by rememberCrossWindowBlurEnabled()
        ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(
            alpha = if (blurEnabled) 0.72f else 0.95f
        ),
        scrimColor = Color.Black.copy(alpha = 0.14f),
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
        ) {
            FileHeader(incomingFile = incomingFile)

            Spacer(modifier = Modifier.height(12.dp))

            ModeSelector(
                mode = mode,
                allowOpen = !incomingFile.isMultiple,
                onSelectMode = { selectedMode ->
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    viewModel.setMode(selectedMode)
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = uiState,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(150)) togetherWith
                        fadeOut(animationSpec = tween(100)))
                        .using(null)
                },
                label = "open_with_content"
            ) { state ->
                when (state) {
                    is OpenWithViewModel.UiState.CheckingRule,
                    is OpenWithViewModel.UiState.AutoOpening -> Unit
                    is OpenWithViewModel.UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator("Finding apps…")
                        }
                    }
                    is OpenWithViewModel.UiState.AppsFound -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showAllApps) {
                                categorizedAppSections(
                                    pinnedApps = state.apps.filter { it.packageName in pinnedPackages },
                                    supportedApps = state.apps.filter { it.packageName !in pinnedPackages && it.isSupported },
                                    userApps = state.apps.filter { it.packageName !in pinnedPackages && !it.isSupported && !it.isSystemApp },
                                    systemApps = state.apps.filter { it.packageName !in pinnedPackages && !it.isSupported && it.isSystemApp },
                                    pinnedExpanded = pinnedExpanded,
                                    supportedExpanded = supportedExpanded,
                                    userAppsExpanded = userAppsExpanded,
                                    systemAppsExpanded = systemAppsExpanded,
                                    onTogglePinned = { pinnedExpanded = !pinnedExpanded },
                                    onToggleSupported = { supportedExpanded = !supportedExpanded },
                                    onToggleUserApps = { userAppsExpanded = !userAppsExpanded },
                                    onToggleSystemApps = { systemAppsExpanded = !systemAppsExpanded },
                                    enabled = true,
                                    appRepository = viewModel.appRepository,
                                    onAppClick = { app ->
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        viewModel.selectApp(app)
                                    },
                                    onAppLongClick = { app ->
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        viewModel.togglePinnedApp(app.packageName)
                                    }
                                )
                            } else {
                                val pinnedApps = state.apps.filter { it.packageName in pinnedPackages }
                                val unpinnedApps = state.apps.filter { it.packageName !in pinnedPackages }
                                if (pinnedApps.isNotEmpty()) {
                                    item(key = "__header_pinned__", span = { GridItemSpan(4) }) {
                                        ExpandableSectionHeader(
                                            title = "Pinned apps",
                                            count = pinnedApps.size,
                                            expanded = pinnedExpanded,
                                            onToggle = { pinnedExpanded = !pinnedExpanded }
                                        )
                                    }
                                    if (pinnedExpanded) {
                                        items(
                                            items = pinnedApps,
                                            key = { it.packageName }
                                        ) { app ->
                                            AppGridItem(
                                                appName = app.appName,
                                                icon = app.icon,
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                    viewModel.selectApp(app)
                                                },
                                                enabled = true,
                                                packageName = app.packageName,
                                                appRepository = viewModel.appRepository,
                                                onLongClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                    viewModel.togglePinnedApp(app.packageName)
                                                }
                                            )
                                        }
                                    }
                                }
                                items(
                                    items = unpinnedApps,
                                    key = { it.packageName }
                                ) { app ->
                                    AppGridItem(
                                        appName = app.appName,
                                        icon = app.icon,
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                            viewModel.selectApp(app)
                                        },
                                        enabled = true,
                                        packageName = app.packageName,
                                        appRepository = viewModel.appRepository,
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            viewModel.togglePinnedApp(app.packageName)
                                        }
                                    )
                                }
                                item(key = "__show_all__") {
                                    ShowAllAppsGridItem(
                                        onClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                            viewModel.showAllSupportedApps()
                                        }
                                    )
                                }
                            }
                        }
                    }
                    is OpenWithViewModel.UiState.NoAppsFound -> {
                        val actionLabel = if (mode == OpenWithMode.OPEN) "open" else "share"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SearchOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                            Text(
                                text = "No matching apps found",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "No disabled or additional applications can $actionLabel this file.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                            )
                            if (!showAllApps) {
                                TextButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        viewModel.showAllSupportedApps()
                                    }
                                ) {
                                    Text("Show all apps")
                                }
                            }
                        }
                    }
                    is OpenWithViewModel.UiState.Enabling -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator("Enabling ${state.app.appName}…")
                        }
                    }
                    is OpenWithViewModel.UiState.LaunchSuccess -> {
                        LaunchedEffect(Unit) {
                            onDismiss()
                        }
                    }
                    is OpenWithViewModel.UiState.Error -> {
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
                            TextButton(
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
        }
    }
}

@Composable
private fun FileHeader(incomingFile: IncomingFile) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        tint = MaterialTheme.colorScheme.surfaceContainerHigh,
        alpha = 0.62f,
        fallbackAlpha = 0.88f
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val title = if (incomingFile.isMultiple) {
                    "${incomingFile.uris.size} files"
                } else {
                    incomingFile.displayName ?: incomingFile.primaryUri.toString()
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = incomingFile.mimeType ?: "*/*"
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(
    mode: OpenWithMode,
    allowOpen: Boolean,
    onSelectMode: (OpenWithMode) -> Unit
) {
    val options = listOf(
        Triple(OpenWithMode.OPEN, "Open with", Icons.AutoMirrored.Outlined.OpenInNew),
        Triple(OpenWithMode.SHARE, "Share to", Icons.Outlined.Share)
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (optionMode, label, icon) ->
            val enabled = optionMode != OpenWithMode.OPEN || allowOpen
            SegmentedButton(
                selected = mode == optionMode,
                onClick = { onSelectMode(optionMode) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {
                    SegmentedButtonDefaults.Icon(active = mode == optionMode) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            ) {
                Text(label)
            }
        }
    }
}
