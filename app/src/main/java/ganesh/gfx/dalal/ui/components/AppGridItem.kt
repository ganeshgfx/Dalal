package ganesh.gfx.dalal.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.ui.theme.GlassSurface

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppGridItem(
    appName: String,
    icon: Bitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    packageName: String? = null,
    appRepository: AppRepository? = null,
    onLongClick: (() -> Unit)? = null
) {
    val imageBitmap = remember(icon) { icon?.asImageBitmap() }
    val shape = RoundedCornerShape(20.dp)
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics { contentDescription = "Open with $appName" },
        shape = shape,
        tint = MaterialTheme.colorScheme.surfaceContainerHigh,
        alpha = 0.62f,
        fallbackAlpha = 0.88f
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp)
                )
            } else if (packageName != null && appRepository != null) {
                LazyAppIcon(
                    packageName = packageName,
                    appRepository = appRepository,
                    modifier = Modifier.size(44.dp)
                )
            }
            Text(
                text = appName,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ShowAllAppsGridItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        tint = MaterialTheme.colorScheme.surfaceContainerHighest,
        alpha = 0.68f,
        fallbackAlpha = 0.90f
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Apps,
                    contentDescription = "Show all apps",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "All apps",
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ExpandableSectionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$title ($count)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

fun LazyGridScope.categorizedAppSections(
    pinnedApps: List<InstalledApp> = emptyList(),
    supportedApps: List<InstalledApp>,
    userApps: List<InstalledApp>,
    systemApps: List<InstalledApp>,
    pinnedExpanded: Boolean = true,
    supportedExpanded: Boolean,
    userAppsExpanded: Boolean,
    systemAppsExpanded: Boolean,
    onTogglePinned: () -> Unit = {},
    onToggleSupported: () -> Unit,
    onToggleUserApps: () -> Unit,
    onToggleSystemApps: () -> Unit,
    enabled: Boolean,
    appRepository: AppRepository,
    onAppClick: (InstalledApp) -> Unit,
    onAppLongClick: ((InstalledApp) -> Unit)? = null
) {
    val sections = listOf(
        SectionData("Pinned apps", "__header_pinned__", pinnedApps, pinnedExpanded, onTogglePinned),
        SectionData("Supported apps", "__header_supported__", supportedApps, supportedExpanded, onToggleSupported),
        SectionData("User installed apps", "__header_user__", userApps, userAppsExpanded, onToggleUserApps),
        SectionData("System apps", "__header_system__", systemApps, systemAppsExpanded, onToggleSystemApps)
    ).filter { it.apps.isNotEmpty() }

    sections.forEach { section ->
        item(key = section.key, span = { GridItemSpan(4) }) {
            ExpandableSectionHeader(
                title = section.title,
                count = section.apps.size,
                expanded = section.expanded,
                onToggle = section.onToggle
            )
        }
        if (section.expanded) {
            items(
                items = section.apps,
                key = { it.packageName }
            ) { app ->
                AppGridItem(
                    appName = app.appName,
                    icon = app.icon,
                    onClick = { onAppClick(app) },
                    enabled = enabled,
                    packageName = app.packageName,
                    appRepository = appRepository,
                    onLongClick = onAppLongClick?.let { callback -> { callback(app) } }
                )
            }
        }
    }
}

private data class SectionData(
    val title: String,
    val key: String,
    val apps: List<InstalledApp>,
    val expanded: Boolean,
    val onToggle: () -> Unit
)
