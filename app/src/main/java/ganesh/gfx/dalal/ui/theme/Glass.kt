package ganesh.gfx.dalal.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.PixelFormat
import android.view.ViewParent
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import java.util.function.Consumer

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Observes system cross-window blur availability (disables automatically on Battery Saver,
 * thermal throttling, or Developer Options override).
 */
@Composable
fun rememberCrossWindowBlurEnabled(): State<Boolean> {
    val context = LocalContext.current
    val windowManager = remember(context) {
        context.getSystemService(WindowManager::class.java)
    }
    val state = remember(windowManager) {
        mutableStateOf(windowManager?.isCrossWindowBlurEnabled ?: false)
    }

    DisposableEffect(windowManager) {
        if (windowManager == null) {
            onDispose { }
        } else {
            val listener = Consumer<Boolean> { enabled ->
                state.value = enabled
            }
            windowManager.addCrossWindowBlurEnabledListener(listener)
            onDispose {
                windowManager.removeCrossWindowBlurEnabledListener(listener)
            }
        }
    }

    return state
}

/**
 * Applies native Android cross-window blur behind the current Activity window.
 */
@Composable
fun WindowBlurEffect(
    enabled: Boolean = true,
    blurBehindRadius: Int = 64,
    backgroundBlurRadius: Int = 0
) {
    val context = LocalContext.current
    val view = LocalView.current
    val window = remember(context, view) {
        var current: ViewParent? = view.parent
        var dialogWindow: android.view.Window? = null
        while (current != null) {
            if (current is DialogWindowProvider) {
                dialogWindow = current.window
                break
            }
            current = current.parent
        }
        dialogWindow ?: context.findActivity()?.window
    }

    DisposableEffect(window, enabled, blurBehindRadius, backgroundBlurRadius) {
        if (window != null) {
            if (enabled && (blurBehindRadius > 0 || backgroundBlurRadius > 0)) {
                window.setFormat(PixelFormat.TRANSLUCENT)
            }
            if (enabled && blurBehindRadius > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    this.blurBehindRadius = blurBehindRadius
                }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    this.blurBehindRadius = 0
                }
            }
            window.setBackgroundBlurRadius(if (enabled) backgroundBlurRadius else 0)
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    this.blurBehindRadius = 0
                }
                window.setBackgroundBlurRadius(0)
            }
        }
    }
}

/**
 * Android 17 Material 3 Expressive frosted-glass surface with dynamic color tinting,
 * adaptive translucency fallback when system blur is disabled, and specular hairline border.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    alpha: Float = 0.72f,
    fallbackAlpha: Float = 0.92f,
    borderAlpha: Float = 0.22f,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val blurEnabled by rememberCrossWindowBlurEnabled()
    val dark = isSystemInDarkTheme()
    val effectiveAlpha = if (blurEnabled) alpha else fallbackAlpha.coerceAtLeast(alpha)
    val rimColorTop = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (dark) borderAlpha else (borderAlpha * 1.4f).coerceAtMost(0.45f)
    )
    val rimColorBottom = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)

    Surface(
        modifier = modifier,
        shape = shape,
        color = tint.copy(alpha = effectiveAlpha),
        contentColor = MaterialTheme.colorScheme.contentColorFor(tint),
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = BorderStroke(
            width = 0.85.dp,
            brush = Brush.linearGradient(
                colors = listOf(rimColorTop, rimColorBottom)
            )
        ),
        content = content
    )
}

/**
 * Subtle dynamic-color ambient mesh backdrop for full-screen app pages so frosted-glass
 * cards, top bars, and floating controls exhibit depth and color refraction.
 */
@Composable
fun DalalAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val primary = MaterialTheme.colorScheme.primaryContainer
    val tertiary = MaterialTheme.colorScheme.tertiaryContainer
    val secondary = MaterialTheme.colorScheme.secondaryContainer
    val base = MaterialTheme.colorScheme.surfaceContainerLowest

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(base)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(72.dp)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.12f),
                    radius = size.maxDimension * 0.48f
                ),
                radius = size.maxDimension * 0.48f,
                center = Offset(size.width * 0.15f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tertiary.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.32f),
                    radius = size.maxDimension * 0.44f
                ),
                radius = size.maxDimension * 0.44f,
                center = Offset(size.width * 0.88f, size.height * 0.32f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(size.width * 0.42f, size.height * 0.86f),
                    radius = size.maxDimension * 0.50f
                ),
                radius = size.maxDimension * 0.50f,
                center = Offset(size.width * 0.42f, size.height * 0.86f)
            )
        }
        content()
    }
}

@Composable
fun glassListItemColors(): ListItemColors = ListItemDefaults.colors(
    containerColor = Color.Transparent
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassLargeTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
)
