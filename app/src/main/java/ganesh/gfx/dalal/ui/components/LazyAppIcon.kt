package ganesh.gfx.dalal.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import ganesh.gfx.dalal.data.AppRepository

/**
 * Lazily loads and caches app icons off the main thread without blocking list initialization.
 */
@Composable
fun LazyAppIcon(
    packageName: String,
    appRepository: AppRepository,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    val cached = remember(packageName) { appRepository.getCachedIcon(packageName) }
    val icon by produceState(initialValue = cached, key1 = packageName) {
        if (value == null) {
            value = appRepository.loadIcon(packageName)
        }
    }
    val currentIcon = icon
    if (currentIcon != null) {
        Image(
            bitmap = currentIcon,
            contentDescription = null,
            alpha = alpha,
            modifier = modifier
        )
    } else {
        Spacer(modifier = modifier)
    }
}
