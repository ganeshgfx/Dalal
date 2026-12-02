package ganesh.gfx.dalal.domain.model

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

/**
 * Represents a disabled or additional application that can handle a specific URI.
 */
@Immutable
data class InstalledApp(
    val packageName: String,
    val appName: String,
    val icon: Bitmap?,
    val activityName: String,
    val isEnabled: Boolean,
    val enabledState: Int,
    val isSupported: Boolean = true,
    val isSystemApp: Boolean = false
) {
    /**
     * Full component name for explicit intent targeting.
     */
    val componentName: String get() = "$packageName/$activityName"
}
