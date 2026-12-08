package ganesh.gfx.dalal.assistant

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.ui.theme.DalalTheme
import ganesh.gfx.dalal.ui.theme.GlassSurface
import ganesh.gfx.dalal.ui.theme.WindowBlurEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class OcrAssistActivity : ComponentActivity() {

    private var payloadState by mutableStateOf<OcrSessionPayload?>(null)
    private var fromAssistantState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntent(intent)

        val preferencesRepository = PreferencesRepository(applicationContext)

        setContent {
            val themeMode by preferencesRepository.themeMode.collectAsState(
                initial = PreferencesRepository.ThemeMode.SYSTEM
            )
            val darkTheme = when (themeMode) {
                PreferencesRepository.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                PreferencesRepository.ThemeMode.LIGHT -> false
                PreferencesRepository.ThemeMode.DARK -> true
            }
            DalalTheme(darkTheme = darkTheme) {
                WindowBlurEffect(enabled = true, blurBehindRadius = 48)
                CircleToSearchScreen(
                    initialPayload = payloadState,
                    fromAssistant = fromAssistantState,
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        fromAssistantState = intent?.getBooleanExtra(EXTRA_FROM_ASSISTANT, false) == true ||
            intent?.action == Intent.ACTION_ASSIST
        val consumed = OcrSessionHolder.consume()
        if (consumed != null) {
            payloadState = consumed
        }
    }

    companion object {
        const val EXTRA_FROM_ASSISTANT = "extra_from_assistant"
    }
}

private enum class DragMode {
    NONE,
    DRAW_LASSO,
    MOVE_CROP,
    RESIZE_TL,
    RESIZE_TR,
    RESIZE_BL,
    RESIZE_BR
}

@Composable
private fun CircleToSearchScreen(
    initialPayload: OcrSessionPayload?,
    fromAssistant: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var activeBitmap by remember(initialPayload) { mutableStateOf(initialPayload?.screenshot) }
    val assistFallbackText = initialPayload?.assistFallbackText

    var isProcessing by remember(activeBitmap) { mutableStateOf(activeBitmap != null) }
    var ocrResult by remember(activeBitmap) { mutableStateOf<OcrResult?>(null) }
    var ocrError by remember(activeBitmap) { mutableStateOf<String?>(null) }
    var selectedLineIndices by remember(activeBitmap) { mutableStateOf(setOf<Int>()) }
    var cropRect by remember(activeBitmap) { mutableStateOf<Rect?>(null) }
    var showAllTextSheet by remember(activeBitmap) { mutableStateOf(false) }
    var uiEntered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        uiEntered = true
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
                if (decoded != null) {
                    activeBitmap = decoded
                } else {
                    Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(activeBitmap) {
        val bitmap = activeBitmap ?: return@LaunchedEffect
        isProcessing = true
        ocrError = null
        selectedLineIndices = emptySet()
        cropRect = null
        showAllTextSheet = false
        try {
            val result = withContext(Dispatchers.Default) {
                OcrEngine.recognize(bitmap)
            }
            ocrResult = result
        } catch (t: Throwable) {
            Log.e("DalalOCR", "OCR recognition failed", t)
            ocrResult = null
            ocrError = t.message ?: "OCR failed"
        } finally {
            isProcessing = false
        }
    }

    // Back button clears selection first, then closes overlay
    BackHandler {
        when {
            showAllTextSheet -> showAllTextSheet = false
            cropRect != null -> cropRect = null
            selectedLineIndices.isNotEmpty() -> selectedLineIndices = emptySet()
            else -> onClose()
        }
    }

    val selectedLinesText = remember(ocrResult, selectedLineIndices) {
        val lines = ocrResult?.lines.orEmpty()
        selectedLineIndices.sorted()
            .mapNotNull { lines.getOrNull(it)?.text }
            .joinToString("\n")
    }

    val croppedRegionText = remember(ocrResult, cropRect) {
        val rect = cropRect ?: return@remember ""
        val lines = ocrResult?.lines.orEmpty()
        lines.filter { block ->
            val box = block.boundingBox ?: return@filter false
            Rect.intersects(rect, box)
        }.joinToString("\n") { it.text }
    }

    val activeTextForActions = when {
        cropRect != null -> croppedRegionText
        selectedLineIndices.isNotEmpty() -> selectedLinesText
        showAllTextSheet -> ocrResult?.fullText ?: assistFallbackText.orEmpty()
        else -> ""
    }

    val detectedUrls = remember(activeTextForActions) {
        OcrEngine.extractUrls(activeTextForActions)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (activeBitmap != null) 0.92f else 0.55f))
    ) {
        val bitmap = activeBitmap
        if (bitmap != null) {
            CircleCanvas(
                bitmap = bitmap,
                isProcessing = isProcessing,
                lines = ocrResult?.lines.orEmpty(),
                selectedLineIndices = selectedLineIndices,
                cropRect = cropRect,
                uiEntered = uiEntered,
                onTapPoint = { imgX, imgY, padPx ->
                    if (cropRect != null) {
                        val r = cropRect!!
                        if (imgX < r.left || imgX > r.right || imgY < r.top || imgY > r.bottom) {
                            cropRect = null
                        }
                        return@CircleCanvas
                    }
                    val lines = ocrResult?.lines.orEmpty()
                    val hitIndex = lines.indexOfFirst { block ->
                        val box = block.boundingBox ?: return@indexOfFirst false
                        imgX >= box.left - padPx && imgX <= box.right + padPx &&
                            imgY >= box.top - padPx && imgY <= box.bottom + padPx
                    }
                    if (hitIndex >= 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedLineIndices = if (hitIndex in selectedLineIndices) {
                            selectedLineIndices - hitIndex
                        } else {
                            selectedLineIndices + hitIndex
                        }
                    } else {
                        selectedLineIndices = emptySet()
                    }
                },
                onCropChanged = { newRect, isNew ->
                    if (isNew) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedLineIndices = emptySet()
                    }
                    cropRect = newRect
                },
                onCopySelectedText = {
                    if (selectedLinesText.isNotEmpty()) {
                        copyTextToClipboard(context, selectedLinesText)
                    }
                },
                onShareSelectedText = {
                    if (selectedLinesText.isNotEmpty()) {
                        shareText(context, selectedLinesText)
                    }
                },
                onClearSelection = {
                    selectedLineIndices = emptySet()
                }
            )

            // Subtle Circle-to-Search glowing edge shimmer
            EdgeGlowOverlay()
        } else {
            // Fallback card when no screenshot was captured (e.g. Settings test or Use Screenshot off)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    alpha = 0.88f,
                    fallbackAlpha = 0.96f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Screen OCR",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(onClick = onClose) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close")
                            }
                        }

                        if (!assistFallbackText.isNullOrBlank()) {
                            Text(
                                text = "Extracted from screen structure",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            SelectionContainer {
                                Text(
                                    text = assistFallbackText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { copyTextToClipboard(context, assistFallbackText) }) {
                                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                FilledTonalButton(onClick = { shareText(context, assistFallbackText) }) {
                                    Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        } else if (fromAssistant) {
                            Text(
                                text = "Android did not pass a screenshot. Enable \"Use screenshot\" in Digital assistant settings, or pick an image.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Pick an image or screenshot to circle & copy text or image regions.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Outlined.Image, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Image")
                            }
                            if (fromAssistant) {
                                OutlinedButton(onClick = { openAssistantSettings(context) }) {
                                    Icon(Icons.Outlined.Settings, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Settings")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expandable "All Text" glass sheet when requested
        AnimatedVisibility(
            visible = showAllTextSheet && bitmap != null,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it / 4 }
            ) + fadeIn(tween(200)),
            exit = slideOutVertically(
                animationSpec = tween(160),
                targetOffsetY = { it / 4 }
            ) + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
        ) {
            val fullText = ocrResult?.fullText.orEmpty()
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                alpha = 0.88f,
                fallbackAlpha = 0.96f
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (fullText.isEmpty()) "No text found" else "All Screen Text",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showAllTextSheet = false }) {
                            Text("Done")
                        }
                    }

                    if (fullText.isNotEmpty()) {
                        if (detectedUrls.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                detectedUrls.forEach { url ->
                                    AssistChip(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = url.removePrefix("https://").removePrefix("http://"),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp))
                                        }
                                    )
                                }
                            }
                        }

                        SelectionContainer {
                            Text(
                                text = fullText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { copyTextToClipboard(context, fullText) }) {
                                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy All")
                            }
                            FilledTonalButton(onClick = { shareText(context, fullText) }) {
                                Icon(Icons.Outlined.Share, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }

        // Floating Circle-to-Search style bottom pill
        AnimatedVisibility(
            visible = bitmap != null && uiEntered,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it }
            ) + fadeIn(tween(220)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (bitmap != null) {
                FloatingBottomPill(
                    isProcessing = isProcessing,
                    ocrError = ocrError,
                    hasCrop = cropRect != null,
                    selectedPreviewText = if (!showAllTextSheet && cropRect != null) croppedRegionText else "",
                    hasCroppedText = croppedRegionText.isNotEmpty(),
                    hasSelectedText = selectedLineIndices.isNotEmpty(),
                    detectedUrls = if (!showAllTextSheet) detectedUrls else emptyList(),
                    onClose = onClose,
                    onCopyText = {
                        if (activeTextForActions.isNotEmpty()) {
                            copyTextToClipboard(context, activeTextForActions)
                        }
                    },
                    onShareText = {
                        if (activeTextForActions.isNotEmpty()) {
                            shareText(context, activeTextForActions)
                        }
                    },
                    onCopyImage = {
                        val rect = cropRect ?: return@FloatingBottomPill
                        scope.launch {
                            val cropped = withContext(Dispatchers.Default) { cropBitmap(bitmap, rect) }
                            copyImageToClipboard(context, cropped)
                        }
                    },
                    onSaveImage = {
                        val rect = cropRect ?: return@FloatingBottomPill
                        scope.launch {
                            val cropped = withContext(Dispatchers.Default) { cropBitmap(bitmap, rect) }
                            saveImageToGallery(context, cropped)
                        }
                    },
                    onShareImage = {
                        val rect = cropRect ?: return@FloatingBottomPill
                        scope.launch {
                            val cropped = withContext(Dispatchers.Default) { cropBitmap(bitmap, rect) }
                            shareImage(context, cropped)
                        }
                    },
                    onOpenUrl = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onToggleAllText = { showAllTextSheet = !showAllTextSheet },
                    onPickImage = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun CircleCanvas(
    bitmap: Bitmap,
    isProcessing: Boolean,
    lines: List<OcrBlock>,
    selectedLineIndices: Set<Int>,
    cropRect: Rect?,
    uiEntered: Boolean,
    onTapPoint: (imgX: Float, imgY: Float, padPx: Float) -> Unit,
    onCropChanged: (rect: Rect, isNew: Boolean) -> Unit,
    onCopySelectedText: () -> Unit,
    onShareSelectedText: () -> Unit,
    onClearSelection: () -> Unit
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val secondaryColor = MaterialTheme.colorScheme.tertiary

    val currentOnTapPoint by rememberUpdatedState(onTapPoint)
    val currentOnCropChanged by rememberUpdatedState(onCropChanged)

    val lassoPoints = remember { mutableStateListOf<Offset>() }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var dragStartCrop by remember { mutableStateOf<Rect?>(null) }
    var dragCumulativeImgDelta by remember { mutableStateOf(Offset.Zero) }

    val imageScale by animateFloatAsState(
        targetValue = if (uiEntered) 1f else 1.02f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "screen_settle"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (cropRect != null) 0.50f else 0.14f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "scrim_alpha"
    )
    val highlightsAlpha by animateFloatAsState(
        targetValue = if (lines.isNotEmpty()) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "highlights_alpha"
    )
    val scanTransition = rememberInfiniteTransition(label = "scan_wave")
    val scanProgress by scanTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan_progress"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = imageScale
                scaleY = imageScale
            },
        contentAlignment = Alignment.Center
    ) {
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val boxHeightPx = with(density) { maxHeight.toPx() }
        val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
        val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
        val scale = min(boxWidthPx / imgW, boxHeightPx / imgH)
        val offsetX = (boxWidthPx - imgW * scale) / 2f
        val offsetY = (boxHeightPx - imgH * scale) / 2f
        val tapPadImg = with(density) { 8.dp.toPx() } / scale
        val handleHitPx = with(density) { 28.dp.toPx() }
        val minCropImgPx = max(32f, with(density) { 28.dp.toPx() } / scale)

        Image(
            bitmap = imageBitmap,
            contentDescription = "Captured screen",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Required so BlendMode.Clear punches a clean transparent hole in the scrim
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .pointerInput(scale, offsetX, offsetY, tapPadImg) {
                    detectTapGestures { tap ->
                        val imgX = (tap.x - offsetX) / scale
                        val imgY = (tap.y - offsetY) / scale
                        currentOnTapPoint(imgX, imgY, tapPadImg)
                    }
                }
                .pointerInput(cropRect, scale, offsetX, offsetY, bitmap) {
                    detectDragGestures(
                        onDragStart = { start ->
                            dragCumulativeImgDelta = Offset.Zero
                            val currentCrop = cropRect
                            if (currentCrop != null) {
                                val left = currentCrop.left * scale + offsetX
                                val top = currentCrop.top * scale + offsetY
                                val right = currentCrop.right * scale + offsetX
                                val bottom = currentCrop.bottom * scale + offsetY

                                dragStartCrop = currentCrop
                                dragMode = when {
                                    hypot(start.x - left, start.y - top) <= handleHitPx -> DragMode.RESIZE_TL
                                    hypot(start.x - right, start.y - top) <= handleHitPx -> DragMode.RESIZE_TR
                                    hypot(start.x - left, start.y - bottom) <= handleHitPx -> DragMode.RESIZE_BL
                                    hypot(start.x - right, start.y - bottom) <= handleHitPx -> DragMode.RESIZE_BR
                                    start.x in left..right && start.y in top..bottom -> DragMode.MOVE_CROP
                                    else -> {
                                        lassoPoints.clear()
                                        lassoPoints.add(start)
                                        DragMode.DRAW_LASSO
                                    }
                                }
                            } else {
                                lassoPoints.clear()
                                lassoPoints.add(start)
                                dragMode = DragMode.DRAW_LASSO
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            when (dragMode) {
                                DragMode.DRAW_LASSO -> {
                                    lassoPoints.add(change.position)
                                }
                                DragMode.MOVE_CROP,
                                DragMode.RESIZE_TL,
                                DragMode.RESIZE_TR,
                                DragMode.RESIZE_BL,
                                DragMode.RESIZE_BR -> {
                                    val base = dragStartCrop ?: return@detectDragGestures
                                    dragCumulativeImgDelta += Offset(dragAmount.x / scale, dragAmount.y / scale)
                                    val dx = dragCumulativeImgDelta.x.roundToInt()
                                    val dy = dragCumulativeImgDelta.y.roundToInt()
                                    val updated = computeAdjustedCrop(
                                        base = base,
                                        mode = dragMode,
                                        dx = dx,
                                        dy = dy,
                                        maxW = bitmap.width,
                                        maxH = bitmap.height,
                                        minSize = minCropImgPx.roundToInt()
                                    )
                                    currentOnCropChanged(updated, false)
                                }
                                DragMode.NONE -> Unit
                            }
                        },
                        onDragEnd = {
                            if (dragMode == DragMode.DRAW_LASSO && lassoPoints.size >= 4) {
                                val minX = lassoPoints.minOf { it.x }
                                val maxX = lassoPoints.maxOf { it.x }
                                val minY = lassoPoints.minOf { it.y }
                                val maxY = lassoPoints.maxOf { it.y }

                                val imgLeft = ((minX - offsetX) / scale).roundToInt().coerceIn(0, bitmap.width - 1)
                                val imgTop = ((minY - offsetY) / scale).roundToInt().coerceIn(0, bitmap.height - 1)
                                val imgRight = ((maxX - offsetX) / scale).roundToInt().coerceIn(imgLeft + 1, bitmap.width)
                                val imgBottom = ((maxY - offsetY) / scale).roundToInt().coerceIn(imgTop + 1, bitmap.height)

                                if (abs(imgRight - imgLeft) >= minCropImgPx &&
                                    abs(imgBottom - imgTop) >= minCropImgPx
                                ) {
                                    currentOnCropChanged(Rect(imgLeft, imgTop, imgRight, imgBottom), true)
                                }
                            }
                            lassoPoints.clear()
                            dragMode = DragMode.NONE
                            dragStartCrop = null
                        },
                        onDragCancel = {
                            lassoPoints.clear()
                            dragMode = DragMode.NONE
                            dragStartCrop = null
                        }
                    )
                }
        ) {
            // Smooth dim scrim across screen
            drawRect(color = Color.Black.copy(alpha = scrimAlpha))

            // Smooth vertical scan beam while OCR runs
            if (isProcessing) {
                val bandHeight = size.height * 0.22f
                val bandTop = -bandHeight + (size.height + bandHeight) * scanProgress
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF4FC3F7).copy(alpha = 0.22f),
                            Color(0xFF7C4DFF).copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        startY = bandTop,
                        endY = bandTop + bandHeight
                    )
                )
            }

            // Punch clear hole for active crop region
            if (cropRect != null) {
                val left = cropRect.left * scale + offsetX
                val top = cropRect.top * scale + offsetY
                val width = cropRect.width() * scale
                val height = cropRect.height() * scale
                val radiusPx = 16.dp.toPx()

                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    blendMode = BlendMode.Clear
                )

                // Subtle hairline frame
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF4FC3F7).copy(alpha = 0.75f),
                            Color(0xFF7C4DFF).copy(alpha = 0.75f),
                            Color(0xFFFF4081).copy(alpha = 0.70f)
                        ),
                        start = Offset(left, top),
                        end = Offset(left + width, top + height)
                    ),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Clean L-shaped rounded corner brackets
                val bracketLen = min(20.dp.toPx(), min(width, height) * 0.35f)
                val bracketStroke = Stroke(
                    width = 3.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val bracketPath = Path().apply {
                    // Top-left
                    moveTo(left, top + bracketLen)
                    lineTo(left, top)
                    lineTo(left + bracketLen, top)
                    // Top-right
                    moveTo(left + width - bracketLen, top)
                    lineTo(left + width, top)
                    lineTo(left + width, top + bracketLen)
                    // Bottom-left
                    moveTo(left, top + height - bracketLen)
                    lineTo(left, top + height)
                    lineTo(left + bracketLen, top + height)
                    // Bottom-right
                    moveTo(left + width - bracketLen, top + height)
                    lineTo(left + width, top + height)
                    lineTo(left + width, top + height - bracketLen)
                }
                drawPath(
                    path = bracketPath,
                    color = Color.White,
                    style = bracketStroke
                )
            }

            // Text line highlights (subtle when idle, crisp when selected or inside crop)
            if (highlightsAlpha > 0f) {
                lines.forEachIndexed { index, block ->
                    val rect = block.boundingBox ?: return@forEachIndexed
                    val isSelected = index in selectedLineIndices
                    val inCrop = cropRect != null && Rect.intersects(cropRect, rect)
                    if (cropRect != null && !inCrop) return@forEachIndexed

                    val topLeft = Offset(rect.left * scale + offsetX, rect.top * scale + offsetY)
                    val size = Size(rect.width() * scale, rect.height() * scale)
                    val color = if (isSelected) secondaryColor else Color(0xFF4FC3F7)
                    val fillAlpha = when {
                        isSelected -> 0.34f
                        inCrop -> 0.18f
                        else -> 0.08f
                    } * highlightsAlpha
                    val strokeAlpha = when {
                        isSelected -> 0.92f
                        inCrop -> 0.65f
                        else -> 0.28f
                    } * highlightsAlpha

                    drawRoundRect(
                        color = color.copy(alpha = fillAlpha),
                        topLeft = topLeft,
                        size = size,
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawRoundRect(
                        color = color.copy(alpha = strokeAlpha),
                        topLeft = topLeft,
                        size = size,
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = (if (isSelected) 1.75.dp else 0.75.dp).toPx())
                    )
                }
            }

            // Active freehand glowing lasso stroke
            if (lassoPoints.size > 1) {
                val path = Path().apply {
                    moveTo(lassoPoints.first().x, lassoPoints.first().y)
                    for (i in 1 until lassoPoints.size) {
                        lineTo(lassoPoints[i].x, lassoPoints[i].y)
                    }
                }
                val glowBrush = Brush.linearGradient(
                    colors = listOf(Color(0xFF4FC3F7), Color(0xFF7C4DFF), Color(0xFFFF4081))
                )
                drawPath(
                    path = path,
                    brush = glowBrush,
                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    alpha = 0.30f
                )
                drawPath(
                    path = path,
                    brush = glowBrush,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        // Floating Copy / Share pill positioned right next to selected text
        val selectionImgBounds = remember(lines, selectedLineIndices) {
            if (selectedLineIndices.isEmpty()) {
                null
            } else {
                var union: Rect? = null
                selectedLineIndices.forEach { idx ->
                    val box = lines.getOrNull(idx)?.boundingBox ?: return@forEach
                    union = if (union == null) Rect(box) else Rect(union).apply { union(box) }
                }
                union
            }
        }

        var lastSelectionBounds by remember { mutableStateOf<Rect?>(null) }
        if (selectionImgBounds != null) {
            lastSelectionBounds = selectionImgBounds
        }
        val activeSelectionBounds = selectionImgBounds ?: lastSelectionBounds
        var toolbarSize by remember { mutableStateOf(IntSize.Zero) }

        val targetToolbarOffset = if (activeSelectionBounds != null) {
            val edgeMarginPx = with(density) { 12.dp.toPx() }
            val gapPx = with(density) { 10.dp.toPx() }
            val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 8.dp.toPx() }
            val bottomLimitPx = boxHeightPx -
                WindowInsets.navigationBars.getBottom(density).toFloat() -
                with(density) { 130.dp.toPx() }

            val selLeft = activeSelectionBounds.left * scale + offsetX
            val selTop = activeSelectionBounds.top * scale + offsetY
            val selRight = activeSelectionBounds.right * scale + offsetX
            val selBottom = activeSelectionBounds.bottom * scale + offsetY

            val targetX = ((selLeft + selRight) / 2f - toolbarSize.width / 2f)
                .coerceIn(
                    edgeMarginPx,
                    (boxWidthPx - toolbarSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                )
            val aboveY = selTop - toolbarSize.height - gapPx
            val belowY = selBottom + gapPx
            val rawY = if (aboveY >= statusTopPx) aboveY else belowY
            val targetY = rawY.coerceIn(
                statusTopPx,
                (bottomLimitPx - toolbarSize.height).coerceAtLeast(statusTopPx)
            )
            IntOffset(targetX.roundToInt(), targetY.roundToInt())
        } else {
            IntOffset.Zero
        }

        val animatedToolbarOffset by animateIntOffsetAsState(
            targetValue = targetToolbarOffset,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
            label = "toolbar_offset"
        )

        AnimatedVisibility(
            visible = selectionImgBounds != null && cropRect == null,
            enter = fadeIn(tween(160)) + scaleIn(
                initialScale = 0.90f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium)
            ),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.90f, animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { animatedToolbarOffset }
                .onSizeChanged { toolbarSize = it }
                .graphicsLayer(alpha = if (toolbarSize == IntSize.Zero) 0f else 1f)
        ) {
            GlassSurface(
                shape = RoundedCornerShape(24.dp),
                tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                alpha = 0.94f,
                fallbackAlpha = 0.98f,
                borderAlpha = 0.30f,
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TextButton(
                        onClick = onCopySelectedText,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", fontWeight = FontWeight.Medium)
                    }
                    IconButton(
                        onClick = onShareSelectedText,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = "Share",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Clear selection",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeGlowOverlay() {
    val transition = rememberInfiniteTransition(label = "edge_glow")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shift"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 4.dp.toPx()
        val colors = listOf(
            Color(0xFF4FC3F7).copy(alpha = 0.55f),
            Color(0xFF7C4DFF).copy(alpha = 0.55f),
            Color(0xFFFF4081).copy(alpha = 0.50f),
            Color(0xFF4FC3F7).copy(alpha = 0.55f)
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = colors,
                start = Offset(size.width * shift, 0f),
                end = Offset(size.width * (1f - shift), size.height)
            ),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            style = Stroke(width = strokePx)
        )
    }
}

@Composable
private fun FloatingBottomPill(
    isProcessing: Boolean,
    ocrError: String?,
    hasCrop: Boolean,
    selectedPreviewText: String,
    hasCroppedText: Boolean,
    hasSelectedText: Boolean,
    detectedUrls: List<String>,
    onClose: () -> Unit,
    onCopyText: () -> Unit,
    onShareText: () -> Unit,
    onCopyImage: () -> Unit,
    onSaveImage: () -> Unit,
    onShareImage: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onToggleAllText: () -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = selectedPreviewText.isNotBlank(),
            enter = expandVertically(spring(dampingRatio = 0.85f)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(120))
        ) {
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                tint = MaterialTheme.colorScheme.surfaceContainerHigh,
                alpha = 0.92f,
                fallbackAlpha = 0.97f,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = selectedPreviewText.replace('\n', ' '),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = detectedUrls.isNotEmpty(),
            enter = expandVertically(spring(dampingRatio = 0.85f)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(120))
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                detectedUrls.forEach { url ->
                    AssistChip(
                        onClick = { onOpenUrl(url) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        label = {
                            Text(
                                text = url.removePrefix("https://").removePrefix("http://"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        GlassSurface(
            shape = RoundedCornerShape(32.dp),
            tint = MaterialTheme.colorScheme.surfaceContainerHigh,
            alpha = 0.92f,
            fallbackAlpha = 0.98f,
            borderAlpha = 0.28f,
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                val pillMode = when {
                    hasCrop -> 1
                    hasSelectedText -> 2
                    else -> 0
                }
                AnimatedContent(
                    targetState = pillMode,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)))
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "pill_mode"
                ) { mode ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (mode) {
                            1 -> {
                                Button(
                                    onClick = onCopyImage,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy Image")
                                }
                                FilledTonalButton(
                                    onClick = onSaveImage,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save")
                                }
                                IconButton(onClick = onShareImage) {
                                    Icon(
                                        Icons.Outlined.Share,
                                        contentDescription = "Share image",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (hasCroppedText) {
                                    FilledTonalButton(
                                        onClick = onCopyText,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy Text")
                                    }
                                }
                            }

                            2 -> {
                                Button(
                                    onClick = onCopyText,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy Text")
                                }
                                FilledTonalButton(
                                    onClick = onShareText,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                                IconButton(onClick = onToggleAllText) {
                                    Icon(
                                        Icons.Outlined.SelectAll,
                                        contentDescription = "All text",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            else -> {
                                if (isProcessing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                Text(
                                    text = when {
                                        isProcessing -> "Scanning screen..."
                                        ocrError != null -> "OCR error: $ocrError"
                                        else -> "Circle image or tap text"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                IconButton(onClick = onToggleAllText) {
                                    Icon(
                                        Icons.Outlined.SelectAll,
                                        contentDescription = "All text",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(onClick = onPickImage) {
                                    Icon(
                                        Icons.Outlined.Image,
                                        contentDescription = "Pick image",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun computeAdjustedCrop(
    base: Rect,
    mode: DragMode,
    dx: Int,
    dy: Int,
    maxW: Int,
    maxH: Int,
    minSize: Int
): Rect {
    return when (mode) {
        DragMode.MOVE_CROP -> {
            val w = base.width()
            val h = base.height()
            val newLeft = (base.left + dx).coerceIn(0, (maxW - w).coerceAtLeast(0))
            val newTop = (base.top + dy).coerceIn(0, (maxH - h).coerceAtLeast(0))
            Rect(newLeft, newTop, (newLeft + w).coerceAtMost(maxW), (newTop + h).coerceAtMost(maxH))
        }
        DragMode.RESIZE_TL -> Rect(
            (base.left + dx).coerceIn(0, base.right - minSize),
            (base.top + dy).coerceIn(0, base.bottom - minSize),
            base.right,
            base.bottom
        )
        DragMode.RESIZE_TR -> Rect(
            base.left,
            (base.top + dy).coerceIn(0, base.bottom - minSize),
            (base.right + dx).coerceIn(base.left + minSize, maxW),
            base.bottom
        )
        DragMode.RESIZE_BL -> Rect(
            (base.left + dx).coerceIn(0, base.right - minSize),
            base.top,
            base.right,
            (base.bottom + dy).coerceIn(base.top + minSize, maxH)
        )
        DragMode.RESIZE_BR -> Rect(
            base.left,
            base.top,
            (base.right + dx).coerceIn(base.left + minSize, maxW),
            (base.bottom + dy).coerceIn(base.top + minSize, maxH)
        )
        else -> base
    }
}

private fun cropBitmap(source: Bitmap, rect: Rect): Bitmap {
    val swSource = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    } else {
        source
    }
    val left = rect.left.coerceIn(0, swSource.width - 1)
    val top = rect.top.coerceIn(0, swSource.height - 1)
    val width = rect.width().coerceIn(1, swSource.width - left)
    val height = rect.height().coerceIn(1, swSource.height - top)
    return Bitmap.createBitmap(swSource, left, top, width, height)
}

private suspend fun writeCropToCacheUri(context: Context, bitmap: Bitmap): Uri =
    withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "ocr_crops").apply { mkdirs() }
        // Clean previous crops to avoid cache bloat
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "crop_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

private suspend fun copyImageToClipboard(context: Context, bitmap: Bitmap) {
    val result = runCatching {
        val uri = writeCropToCacheUri(context, bitmap)
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Cropped Image", uri))
    }
    Toast.makeText(
        context,
        if (result.isSuccess) "Image copied to clipboard" else "Failed to copy image",
        Toast.LENGTH_SHORT
    ).show()
}

private suspend fun saveImageToGallery(context: Context, bitmap: Bitmap) {
    val saved = withContext(Dispatchers.IO) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "Dalal_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Dalal")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }
    Toast.makeText(
        context,
        if (saved) "Saved to Pictures/Dalal" else "Failed to save image",
        Toast.LENGTH_SHORT
    ).show()
}

private suspend fun shareImage(context: Context, bitmap: Bitmap) {
    val uri = runCatching { writeCropToCacheUri(context, bitmap) }.getOrNull() ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share image"))
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("OCR Text", text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Share text"))
}

fun openAssistantSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    )
    for (intent in intents) {
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            return
        }
    }
    Toast.makeText(context, "Could not open Assistant settings", Toast.LENGTH_SHORT).show()
}
