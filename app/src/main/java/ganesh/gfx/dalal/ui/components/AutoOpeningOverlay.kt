package ganesh.gfx.dalal.ui.components

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.theme.WindowBlurEffect
import kotlinx.coroutines.launch
import android.graphics.Color as AndroidColor

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AutoOpeningOverlay(
    app: InstalledApp,
    modifier: Modifier = Modifier,
    hapticKey: Any? = app.packageName
) {
    val view = LocalView.current
    val imageBitmap = remember(app.icon) { app.icon?.asImageBitmap() }
    val fallbackPrimary = MaterialTheme.colorScheme.primary
    val targetAccent = remember(app.icon, fallbackPrimary) {
        extractIconAccentColor(app.icon, fallbackPrimary)
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 220),
        label = "accent_color"
    )
    val containerColor = lerp(
        MaterialTheme.colorScheme.surfaceContainerHigh,
        accentColor,
        0.10f
    )

    val entranceScale = remember { Animatable(0.55f) }
    val entranceAlpha = remember { Animatable(0f) }

    LaunchedEffect(hapticKey) {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    LaunchedEffect(Unit) {
        launch {
            entranceAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            )
        }
        launch {
            entranceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "auto_open_splash")
    val pulseOne by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_one"
    )
    val pulseTwo by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1200,
                delayMillis = 450,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_two"
    )

    WindowBlurEffect(enabled = true, blurBehindRadius = 64)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(156.dp)
                .graphicsLayer {
                    scaleX = entranceScale.value
                    scaleY = entranceScale.value
                    alpha = entranceAlpha.value
                },
            contentAlignment = Alignment.Center
        ) {
            // Subtle expanding pulse rings tinted to the app icon
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseRadius = size.minDimension * 0.36f
                val maxRadius = size.minDimension * 0.49f
                listOf(pulseOne, pulseTwo).forEach { progress ->
                    val radius = baseRadius + (maxRadius - baseRadius) * progress
                    val ringAlpha = (1f - progress) * 0.32f
                    drawCircle(
                        color = accentColor.copy(alpha = ringAlpha),
                        radius = radius,
                        style = Stroke(width = 2.5.dp.toPx() * (1f - progress * 0.5f))
                    )
                }
            }

            // Material 3 Expressive circular wavy progress indicator outside the app icon
            CircularWavyProgressIndicator(
                modifier = Modifier.size(112.dp),
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.20f)
            )

            // App icon centered inside frosted glass pill
            GlassSurface(
                shape = CircleShape,
                tint = containerColor,
                alpha = 0.72f,
                fallbackAlpha = 0.94f,
                borderAlpha = 0.30f,
                shadowElevation = 10.dp
            ) {
                Box(
                    modifier = Modifier.size(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = app.appName,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = app.appName,
                            tint = accentColor,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun extractIconAccentColor(bitmap: Bitmap?, fallback: Color): Color {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return fallback

    val bucketCount = 24
    val bucketWeights = FloatArray(bucketCount)
    val bucketHueSum = FloatArray(bucketCount)
    val bucketSatSum = FloatArray(bucketCount)
    val bucketValSum = FloatArray(bucketCount)

    val stepX = (bitmap.width / 16).coerceAtLeast(1)
    val stepY = (bitmap.height / 16).coerceAtLeast(1)
    val hsv = FloatArray(3)

    for (y in 0 until bitmap.height step stepY) {
        for (x in 0 until bitmap.width step stepX) {
            val pixel = bitmap.getPixel(x, y)
            if (AndroidColor.alpha(pixel) < 128) continue

            AndroidColor.colorToHSV(pixel, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (sat < 0.22f || value < 0.20f) continue
            if (value > 0.96f && sat < 0.30f) continue

            val bucket = ((hsv[0] / 360f) * bucketCount).toInt().coerceIn(0, bucketCount - 1)
            val weight = sat * sat * value
            bucketWeights[bucket] += weight
            bucketHueSum[bucket] += hsv[0] * weight
            bucketSatSum[bucket] += sat * weight
            bucketValSum[bucket] += value * weight
        }
    }

    var bestBucket = -1
    var bestWeight = 0f
    for (i in 0 until bucketCount) {
        if (bucketWeights[i] > bestWeight) {
            bestWeight = bucketWeights[i]
            bestBucket = i
        }
    }

    if (bestBucket == -1 || bestWeight <= 0f) return fallback

    val avgHue = (bucketHueSum[bestBucket] / bestWeight).coerceIn(0f, 360f)
    val avgSat = (bucketSatSum[bestBucket] / bestWeight).coerceIn(0.45f, 0.92f)
    val avgVal = (bucketValSum[bestBucket] / bestWeight).coerceIn(0.55f, 0.92f)

    return Color(AndroidColor.HSVToColor(floatArrayOf(avgHue, avgSat, avgVal)))
}
