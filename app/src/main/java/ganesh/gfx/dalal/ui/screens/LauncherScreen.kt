package ganesh.gfx.dalal.ui.screens

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.domain.FuzzySearch
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.shizuku.ShizukuManager
import ganesh.gfx.dalal.ui.components.LazyAppIcon
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.theme.WindowBlurEffect
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DrawerFilter(val label: String) {
    ALL("All"),
    DISABLED("Frozen"),
    ENABLED("Active")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LauncherScreen(
    apps: List<InstalledApp>,
    isLoading: Boolean,
    homePinnedPackages: Set<String>,
    disableListPackages: Set<String>,
    shizukuState: ShizukuManager.ShizukuState,
    isFreezingAll: Boolean,
    homeResetSignal: Int,
    appRepository: AppRepository,
    onLaunchApp: (InstalledApp) -> Unit,
    onToggleHomePin: (String) -> Unit,
    onToggleAutoDisableList: (String) -> Unit,
    onToggleAppEnabled: (InstalledApp) -> Unit,
    onFreezeAll: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenDalalManager: () -> Unit
) {
    var drawerOpen by remember { mutableStateOf(false) }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var drawerFilter by remember { mutableStateOf(DrawerFilter.ALL) }
    var selectedAppForMenu by remember { mutableStateOf<InstalledApp?>(null) }

    val view = LocalView.current

    // Reset back to Home when user presses system Home button
    LaunchedEffect(homeResetSignal) {
        if (homeResetSignal > 0) {
            drawerOpen = false
            searchQuery = ""
            selectedAppForMenu = null
        }
    }

    // Back on Home does nothing (standard launcher behavior); Back in Drawer closes Drawer
    BackHandler(enabled = true) {
        when {
            selectedAppForMenu != null -> selectedAppForMenu = null
            drawerOpen -> {
                drawerOpen = false
                searchQuery = ""
            }
        }
    }

    // Native Android cross-window blur behind the launcher window when Drawer or Menu is open
    WindowBlurEffect(
        enabled = drawerOpen || selectedAppForMenu != null,
        blurBehindRadius = 80
    )

    val homePinnedApps = remember(apps, homePinnedPackages) {
        apps.filter { it.packageName in homePinnedPackages }
            .sortedBy { it.appName.lowercase() }
    }

    val enabledInFreezeListCount = remember(apps, disableListPackages) {
        apps.count { it.packageName in disableListPackages && it.isEnabled }
    }

    val drawerApps = remember(apps, searchQuery, drawerFilter) {
        val byFilter = when (drawerFilter) {
            DrawerFilter.ALL -> apps
            DrawerFilter.DISABLED -> apps.filter { !it.isEnabled }
            DrawerFilter.ENABLED -> apps.filter { it.isEnabled }
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            byFilter.sortedBy { it.appName.lowercase() }
        } else {
            byFilter
                .mapNotNull { app ->
                    val score = FuzzySearch.score(query, app.appName)
                    if (score != null && score > 0) app to score else null
                }
                .sortedWith(
                    compareByDescending<Pair<InstalledApp, Int>> { it.second }
                        .thenBy { it.first.appName.lowercase() }
                )
                .map { it.first }
        }
    }

    // Live clock state
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val remainder = 60_000L - (nowMillis % 60_000L)
            delay(remainder.coerceIn(1000L, 60_000L))
        }
    }
    val timeText = remember(nowMillis) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMillis))
    }
    val dateText = remember(nowMillis) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMillis))
    }

    val homeContentAlpha by animateFloatAsState(
        targetValue = if (drawerOpen) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "home_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(drawerOpen) {
                if (!drawerOpen) {
                    var totalDrag = 0f
                    detectVerticalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            totalDrag += dragAmount
                            if (totalDrag < -72f) {
                                view.performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE)
                                focusSearchOnOpen = false
                                drawerOpen = true
                            }
                        }
                    )
                }
            }
    ) {
        // Subtle top & bottom gradient scrims so text over bright wallpapers remains readable
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.24f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f)
                        )
                    )
                )
        )

        // HOME SCREEN LAYER
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(homeContentAlpha)
                .blur(if (drawerOpen) 24.dp else 0.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: Clock + Date + Dalal Quick Actions
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-1.5).sp
                            ),
                            color = Color.White
                        )
                        GlassSurface(
                            shape = CircleShape,
                            tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                            alpha = 0.45f,
                            fallbackAlpha = 0.78f,
                            borderAlpha = 0.24f
                        ) {
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (disableListPackages.isNotEmpty()) {
                            GlassSurface(
                                shape = CircleShape,
                                tint = if (enabledInFreezeListCount > 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                alpha = 0.64f,
                                fallbackAlpha = 0.88f,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !isFreezingAll) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        onFreezeAll()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isFreezingAll) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.PauseCircle,
                                            contentDescription = "Freeze apps",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = if (enabledInFreezeListCount > 0) {
                                            "Freeze $enabledInFreezeListCount"
                                        } else {
                                            "Frozen"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        GlassSurface(
                            shape = CircleShape,
                            tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                            alpha = 0.56f,
                            fallbackAlpha = 0.86f,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    onOpenDalalManager()
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Dalal Settings",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Shizuku status banner if not ready
                if (shizukuState !is ShizukuManager.ShizukuState.Ready) {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        tint = MaterialTheme.colorScheme.errorContainer,
                        alpha = 0.68f,
                        fallbackAlpha = 0.90f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                if (shizukuState is ShizukuManager.ShizukuState.NoPermission) {
                                    onRequestShizukuPermission()
                                } else {
                                    onOpenDalalManager()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (shizukuState) {
                                    is ShizukuManager.ShizukuState.NoPermission ->
                                        "Tap to grant Shizuku permission for frozen apps"
                                    is ShizukuManager.ShizukuState.NotRunning ->
                                        "Shizuku not running — tap to open Dalal"
                                    else -> "Shizuku not installed — tap to open Dalal"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Middle: Pinned Home Apps Grid
            if (homePinnedApps.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(homePinnedApps, key = { it.packageName }) { app ->
                        LauncherAppTile(
                            app = app,
                            appRepository = appRepository,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                onLaunchApp(app)
                            },
                            onLongClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                selectedAppForMenu = app
                            },
                            onWhiteText = true
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Bottom Frosted Dock: Search + App Drawer Pill
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = "Swipe up for apps",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(24.dp)
                        .clickable {
                            focusSearchOnOpen = false
                            drawerOpen = true
                        }
                )

                GlassSurface(
                    shape = CircleShape,
                    tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                    alpha = 0.62f,
                    fallbackAlpha = 0.90f,
                    borderAlpha = 0.28f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            focusSearchOnOpen = true
                            drawerOpen = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search apps",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Search apps",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                focusSearchOnOpen = false
                                drawerOpen = true
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apps,
                                contentDescription = "Open App Drawer",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // APP DRAWER LAYER (Android 17 Frosted Glass Sheet)
        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it / 2 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeOut(animationSpec = tween(140))
        ) {
            AppDrawerSheet(
                apps = drawerApps,
                totalCount = apps.size,
                isLoading = isLoading,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                filter = drawerFilter,
                onFilterChange = { drawerFilter = it },
                focusSearchOnOpen = focusSearchOnOpen,
                appRepository = appRepository,
                onLaunchApp = onLaunchApp,
                onLongClickApp = { app ->
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    selectedAppForMenu = app
                },
                onClose = {
                    drawerOpen = false
                    searchQuery = ""
                },
                onOpenDalalManager = onOpenDalalManager
            )
        }

        // LONG-PRESS APP ACTIONS DIALOG (Frosted Glass)
        selectedAppForMenu?.let { app ->
            LauncherAppActionsDialog(
                app = app,
                isPinnedToHome = app.packageName in homePinnedPackages,
                isInDisableList = app.packageName in disableListPackages,
                onDismiss = { selectedAppForMenu = null },
                onLaunch = {
                    selectedAppForMenu = null
                    onLaunchApp(app)
                },
                onToggleHomePin = {
                    onToggleHomePin(app.packageName)
                    selectedAppForMenu = null
                },
                onToggleEnabled = {
                    onToggleAppEnabled(app)
                    selectedAppForMenu = null
                },
                onToggleAutoDisableList = {
                    onToggleAutoDisableList(app.packageName)
                    selectedAppForMenu = null
                },
                onAppInfo = {
                    onOpenAppInfo(app.packageName)
                    selectedAppForMenu = null
                }
            )
        }
    }
}

@Composable
private fun AppDrawerSheet(
    apps: List<InstalledApp>,
    totalCount: Int,
    isLoading: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    filter: DrawerFilter,
    onFilterChange: (DrawerFilter) -> Unit,
    focusSearchOnOpen: Boolean,
    appRepository: AppRepository,
    onLaunchApp: (InstalledApp) -> Unit,
    onLongClickApp: (InstalledApp) -> Unit,
    onClose: () -> Unit,
    onOpenDalalManager: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val focusRequester = remember { FocusRequester() }
    val view = LocalView.current
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (dragOffsetY > 0f && available.y < 0f) {
                    val consumed = available.y.coerceAtLeast(-dragOffsetY)
                    dragOffsetY = (dragOffsetY + consumed).coerceAtLeast(0f)
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    dragOffsetY = (dragOffsetY + available.y).coerceAtLeast(0f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY > 140f || (dragOffsetY > 24f && available.y > 750f)) {
                    dragOffsetY = 0f
                    onClose()
                    return available
                }
                dragOffsetY = 0f
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY > 140f) {
                    dragOffsetY = 0f
                    onClose()
                } else {
                    dragOffsetY = 0f
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(focusSearchOnOpen) {
        if (focusSearchOnOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    GlassSurface(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .nestedScroll(nestedScrollConnection),
        shape = RoundedCornerShape(0.dp),
        tint = MaterialTheme.colorScheme.surfaceContainer,
        alpha = 0.72f,
        fallbackAlpha = 0.94f,
        borderAlpha = 0.14f
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragOffsetY = 0f },
                        onDragEnd = {
                            if (dragOffsetY > 140f) {
                                dragOffsetY = 0f
                                onClose()
                            } else {
                                dragOffsetY = 0f
                            }
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragOffsetY > 0f || dragAmount > 0f) {
                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                            }
                        }
                    )
                }
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
        ) {
            // Drag handle area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                )
            }

            // Frosted Search Pill + Dalal button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSurface(
                    shape = CircleShape,
                    tint = MaterialTheme.colorScheme.surfaceContainerHighest,
                    alpha = 0.68f,
                    fallbackAlpha = 0.92f,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search $totalCount apps...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onSearchQueryChange("") }
                            )
                        }
                    }
                }

                GlassSurface(
                    shape = CircleShape,
                    tint = MaterialTheme.colorScheme.surfaceContainerHighest,
                    alpha = 0.68f,
                    fallbackAlpha = 0.92f,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable { onOpenDalalManager() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Dalal Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filter Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawerFilter.entries.forEach { item ->
                    val selected = filter == item
                    GlassSurface(
                        shape = CircleShape,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        alpha = if (selected) 0.85f else 0.52f,
                        fallbackAlpha = if (selected) 0.96f else 0.82f,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onFilterChange(item)
                            }
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${apps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isLoading && apps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (apps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        LauncherAppTile(
                            app = app,
                            appRepository = appRepository,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                onLaunchApp(app)
                            },
                            onLongClick = { onLongClickApp(app) },
                            onWhiteText = false
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LauncherAppTile(
    app: InstalledApp,
    appRepository: AppRepository,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onWhiteText: Boolean
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            LazyAppIcon(
                packageName = app.packageName,
                appRepository = appRepository,
                modifier = Modifier
                    .size(52.dp)
                    .alpha(if (app.isEnabled) 1f else 0.65f)
            )
            if (!app.isEnabled) {
                GlassSurface(
                    shape = CircleShape,
                    tint = MaterialTheme.colorScheme.secondaryContainer,
                    alpha = 0.88f,
                    fallbackAlpha = 0.98f,
                    modifier = Modifier.size(18.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PauseCircle,
                            contentDescription = "Frozen",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.appName,
            style = MaterialTheme.typography.labelMedium,
            color = if (onWhiteText) Color.White else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LauncherAppActionsDialog(
    app: InstalledApp,
    isPinnedToHome: Boolean,
    isInDisableList: Boolean,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit,
    onToggleHomePin: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleAutoDisableList: () -> Unit,
    onAppInfo: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            shape = RoundedCornerShape(28.dp),
            tint = MaterialTheme.colorScheme.surfaceContainerHigh,
            alpha = 0.78f,
            fallbackAlpha = 0.95f,
            borderAlpha = 0.28f,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (app.isEnabled) "Active" else "Frozen (auto-enables on tap)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                DialogActionRow(
                    icon = Icons.Outlined.PlayArrow,
                    label = if (app.isEnabled) "Open app" else "Enable & Open",
                    onClick = onLaunch
                )
                DialogActionRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (isPinnedToHome) "Unpin from Home" else "Pin to Home",
                    onClick = onToggleHomePin
                )
                DialogActionRow(
                    icon = if (app.isEnabled) Icons.Outlined.PauseCircle else Icons.Outlined.PlayArrow,
                    label = if (app.isEnabled) "Freeze app now" else "Enable app now",
                    onClick = onToggleEnabled
                )
                DialogActionRow(
                    icon = Icons.Outlined.Lock,
                    label = if (isInDisableList) "Remove from Auto-Disable list" else "Add to Auto-Disable list",
                    onClick = onToggleAutoDisableList
                )
                DialogActionRow(
                    icon = Icons.Outlined.Info,
                    label = "App info",
                    onClick = onAppInfo
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
