package ganesh.gfx.dalal.domain.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Represents a disabled or additional application that can handle a specific URI.
 */
@Immutable
data class InstalledApp(
    val packageName: String,
    val appName: String,
    val icon: ImageBitmap?,
    val activityName: String,
    val isEnabled: Boolean,
    val enabledState: Int
) {
    /**
     * Full component name for explicit intent targeting.
     */
    val componentName: String get() = "$packageName/$activityName"
}
