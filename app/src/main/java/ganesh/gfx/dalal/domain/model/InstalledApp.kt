package ganesh.gfx.dalal.domain.model

import android.graphics.drawable.Drawable

/**
 * Represents a disabled application that can handle a specific URI.
 */
data class InstalledApp(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val activityName: String,
    val isEnabled: Boolean,
    val enabledState: Int
) {
    /**
     * Full component name for explicit intent targeting.
     */
    val componentName: String get() = "$packageName/$activityName"
}
