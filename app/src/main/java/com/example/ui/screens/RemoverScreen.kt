package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.features.remover.OnDeviceRemover
import com.example.data.api.CloudBackendService
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.StudioViewModel
import com.example.util.FileManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoverScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPremium: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    var inputBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var resultBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf<String?>(null) }
    var processingEngine by remember { mutableStateOf("On-Device") } // "On-Device", "Photoroom API"
    var cloudProgressState by remember { mutableStateOf("") }
    var photoroomHdRemoval by remember { mutableStateOf(true) }
    var photoroomCrop by remember { mutableStateOf(false) }
    var photoroomBgColor by remember { mutableStateOf<String?>(null) } // null = transparent PNG
    var photoroomErrorMessage by remember { mutableStateOf<String?>(null) }

    var removerMode by remember { mutableStateOf("Auto") } // "Auto", "Chroma-key (Global)", "Chroma-key (Connected)", "Corner-based"
    var tolerance by remember { mutableStateOf(40f) }
    var touchX by remember { mutableStateOf(-1) }
    var touchY by remember { mutableStateOf(-1) }
    var tappedColor by remember { mutableStateOf<Int?>(null) }

    // Refinement/Manual brush states
    var isRefining by remember { mutableStateOf(false) }
    var refinementBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isBrushErase by remember { mutableStateOf(true) } // true = Erase, false = Restore
    var brushPixelSize by remember { mutableStateOf(35f) }
    var showGhostBackdrop by remember { mutableStateOf(true) }

    val undoStack = remember { mutableStateListOf<BrushStroke>() }
    val redoStack = remember { mutableStateListOf<BrushStroke>() }

    var canvasUpdateTrigger by remember { mutableStateOf(0) }
    val activePoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var cursorPosition by remember { mutableStateOf<Offset?>(null) }

    fun mapToBitmap(
        screenX: Float,
        screenY: Float,
        containerWidth: Float,
        containerHeight: Float,
        bitmapWidth: Int,
        bitmapHeight: Int
    ): Pair<Float, Float>? {
        val scaleX = containerWidth / bitmapWidth.toFloat()
        val scaleY = containerHeight / bitmapHeight.toFloat()
        val scale = minOf(scaleX, scaleY)

        val fitWidth = bitmapWidth * scale
        val fitHeight = bitmapHeight * scale

        val offsetX = (containerWidth - fitWidth) / 2f
        val offsetY = (containerHeight - fitHeight) / 2f

        val relativeX = screenX - offsetX
        val relativeY = screenY - offsetY

        val bx = relativeX / scale
        val by = relativeY / scale

        if (bx in 0f..bitmapWidth.toFloat() && by in 0f..bitmapHeight.toFloat()) {
            return Pair(bx, by)
        }
        return null
    }

    val usesLeft = viewModel.getUsageLeft("remover")
    val isPremium by viewModel.isPremium.collectAsState()

    // Load Uri into Bitmap helper
    fun loadBitmapFromUri(uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT < 28) {
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            } else {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bitmap = loadBitmapFromUri(uri)
            if (bitmap != null) {
                inputBitmap = bitmap
                resultBitmap = null
                hasError = null
                touchX = -1
                touchY = -1
                tappedColor = null
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            inputBitmap = bitmap
            resultBitmap = null
            hasError = null
            touchX = -1
            touchY = -1
            tappedColor = null
        }
    }

    Scaffold(
        topBar = {
            if (isRefining) {
                TopAppBar(
                    title = { Text("Manual Brush Refine", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Color.White)) },
                    navigationIcon = {
                        IconButton(onClick = { isRefining = false }) {
                            Icon(
                                imageVector = Icons.Default.Close, 
                                contentDescription = "Cancel",
                                tint = Color.White
                            )
                        }
                    },
                    actions = {
                        // Undo Button
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    val popped = undoStack.removeAt(undoStack.size - 1)
                                    redoStack.add(popped)
                                    // Redraw from scratch
                                    refinementBitmap = resultBitmap!!.copy(Bitmap.Config.ARGB_8888, true)
                                    val canvas = android.graphics.Canvas(refinementBitmap!!)
                                    undoStack.forEach { stroke ->
                                        drawPointsStroke(canvas, stroke.points, stroke.isErase, stroke.brushSize, inputBitmap!!)
                                    }
                                    canvasUpdateTrigger++
                                }
                            },
                            enabled = undoStack.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Undo,
                                contentDescription = "Undo",
                                tint = if (undoStack.isNotEmpty()) Color.White else Color.Gray
                            )
                        }
                        // Redo Button
                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    val popped = redoStack.removeAt(redoStack.size - 1)
                                    undoStack.add(popped)
                                    // Draw popped stroke directly
                                    val canvas = android.graphics.Canvas(refinementBitmap!!)
                                    drawPointsStroke(canvas, popped.points, popped.isErase, popped.brushSize, inputBitmap!!)
                                    canvasUpdateTrigger++
                                }
                            },
                            enabled = redoStack.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Redo,
                                contentDescription = "Redo",
                                tint = if (redoStack.isNotEmpty()) Color.White else Color.Gray
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        // Apply Button
                        IconButton(
                            onClick = {
                                refinementBitmap?.let { finalRefined ->
                                    resultBitmap = finalRefined
                                    viewModel.saveCreation(
                                        bitmap = finalRefined,
                                        tool = "remover",
                                        title = "Refined Cutout",
                                        engineName = "$processingEngine • Manual Brush",
                                        parametersSummary = "Brush Size: ${brushPixelSize.toInt()}px • Strokes: ${undoStack.size}",
                                        sourceBitmap = inputBitmap
                                    )
                                    isRefining = false
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Apply",
                                tint = AccentCyan
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepCharcoal)
                )
            } else {
                TopAppBar(
                    title = { Text("Background Remover", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Color.White)) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Default.ArrowBack, 
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepCharcoal)
                )
            }
        },
        containerColor = DeepCharcoal
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(DeepCharcoal)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isRefining) {
                // Brush refinement workspace: Canvas & controls
                var containerWidth by remember { mutableStateOf(0f) }
                var containerHeight by remember { mutableStateOf(0f) }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(CardSurface)
                        .onSizeChanged { size ->
                            containerWidth = size.width.toFloat()
                            containerHeight = size.height.toFloat()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Checkerboard BG
                    CheckerboardBackground(modifier = Modifier.fillMaxSize())

                    // Original ghost backdrop
                    if (showGhostBackdrop && inputBitmap != null) {
                        Image(
                            bitmap = inputBitmap!!.asImageBitmap(),
                            contentDescription = "Ghost Original",
                            alpha = 0.2f,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    // Active drawing layer
                    refinementBitmap?.let { bmp ->
                        key(canvasUpdateTrigger) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Refinement Canvas",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(bmp, isBrushErase, brushPixelSize) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                if (containerWidth > 0 && containerHeight > 0) {
                                                    val mapped = mapToBitmap(
                                                        offset.x, offset.y,
                                                        containerWidth, containerHeight,
                                                        bmp.width, bmp.height
                                                    )
                                                    if (mapped != null) {
                                                        activePoints.clear()
                                                        activePoints.add(mapped)
                                                        cursorPosition = offset
                                                        drawSegmentOnBitmap(
                                                            bmp,
                                                            mapped.first, mapped.second,
                                                            mapped.first, mapped.second,
                                                            isBrushErase, brushPixelSize,
                                                            inputBitmap!!
                                                        )
                                                        canvasUpdateTrigger++
                                                    }
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val offset = change.position
                                                cursorPosition = offset
                                                if (containerWidth > 0 && containerHeight > 0 && activePoints.isNotEmpty()) {
                                                    val mapped = mapToBitmap(
                                                        offset.x, offset.y,
                                                        containerWidth, containerHeight,
                                                        bmp.width, bmp.height
                                                    )
                                                    if (mapped != null) {
                                                        val prevPoint = activePoints.last()
                                                        activePoints.add(mapped)
                                                        drawSegmentOnBitmap(
                                                            bmp,
                                                            prevPoint.first, prevPoint.second,
                                                            mapped.first, mapped.second,
                                                            isBrushErase, brushPixelSize,
                                                            inputBitmap!!
                                                        )
                                                        canvasUpdateTrigger++
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                if (activePoints.isNotEmpty()) {
                                                    val pointsCopy = activePoints.toList()
                                                    val stroke = BrushStroke(pointsCopy, isBrushErase, brushPixelSize)
                                                    undoStack.add(stroke)
                                                    redoStack.clear()
                                                }
                                                activePoints.clear()
                                                cursorPosition = null
                                            }
                                        )
                                    },
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    // Brush overlay cursor
                    cursorPosition?.let { pos ->
                        val density = LocalDensity.current.density
                        val brushSizeDp = brushPixelSize / density
                        Box(
                            modifier = Modifier
                                .absoluteOffset(
                                    x = with(LocalDensity.current) { (pos.x - (brushSizeDp / 2f)).toDp() },
                                    y = with(LocalDensity.current) { (pos.y - (brushSizeDp / 2f)).toDp() }
                                )
                                .size(brushSizeDp.dp)
                                .border(1.5.dp, Color.White, CircleShape)
                                .border(0.5.dp, Color.Black, CircleShape)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Tool Switchers
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Erase Tool Button
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isBrushErase) AccentPink.copy(alpha = 0.2f) else DarkSurface)
                                    .border(
                                        1.dp,
                                        if (isBrushErase) AccentPink else BorderColor.copy(alpha = 0.5f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { isBrushErase = true }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = null,
                                        tint = if (isBrushErase) AccentPink else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Erase",
                                        color = if (isBrushErase) Color.White else Color.Gray,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            // Restore Keep Tool Button
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (!isBrushErase) AccentCyan.copy(alpha = 0.2f) else DarkSurface)
                                    .border(
                                        1.dp,
                                        if (!isBrushErase) AccentCyan else BorderColor.copy(alpha = 0.5f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { isBrushErase = false }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Brush,
                                        contentDescription = null,
                                        tint = if (!isBrushErase) AccentCyan else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Restore",
                                        color = if (!isBrushErase) Color.White else Color.Gray,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Brush Size Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Brush Size",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${brushPixelSize.toInt()} px",
                                color = AccentCyan,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Slider(
                            value = brushPixelSize,
                            onValueChange = { brushPixelSize = it },
                            valueRange = 10f..150f,
                            colors = SliderDefaults.colors(
                                thumbColor = AccentCyan,
                                activeTrackColor = AccentCyan,
                                inactiveTrackColor = Color.DarkGray
                            ),
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Ghost Backdrop Switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DarkSurface, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Show original backdrop",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Guides you where the subject background is",
                                        color = Color.Gray,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                                    )
                                }
                            }
                            Switch(
                                checked = showGhostBackdrop,
                                onCheckedChange = { showGhostBackdrop = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = AccentCyan,
                                    checkedTrackColor = AccentCyan.copy(alpha = 0.4f),
                                    uncheckedThumbColor = Color.Gray,
                                    uncheckedTrackColor = Color.DarkGray
                                )
                            )
                        }
                    }
                }
            } else {
                // Usage limit indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FlipToBack,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Daily Free Allotment (Remover)",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    text = if (isPremium) "Pro Unlimited" else "$usesLeft uses left",
                    color = AccentCyan,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main Display Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardSurface),
                contentAlignment = Alignment.Center
            ) {
                if (inputBitmap == null) {
                    // Empty state: prompting picker
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = Color.Gray.copy(alpha = 0.5f),
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Photo Loaded",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Take a selfie or select an image from the device gallery.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    if (resultBitmap != null) {
                        // Before / After slider show
                        BeforeAfterSlider(
                            beforeBitmap = inputBitmap!!,
                            afterBitmap = resultBitmap!!,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Original previews before run
                        var containerWidth by remember { mutableStateOf(0f) }
                        var containerHeight by remember { mutableStateOf(0f) }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { size ->
                                    containerWidth = size.width.toFloat()
                                    containerHeight = size.height.toFloat()
                                }
                                .then(
                                    if (removerMode.startsWith("Chroma-key") && !isProcessing) {
                                        Modifier.pointerInput(inputBitmap) {
                                            detectTapGestures { offset ->
                                                if (containerWidth > 0 && containerHeight > 0) {
                                                    val xPct = offset.x / containerWidth
                                                    val yPct = offset.y / containerHeight
                                                    val bx = (xPct * inputBitmap!!.width).toInt().coerceIn(0, inputBitmap!!.width - 1)
                                                    val by = (yPct * inputBitmap!!.height).toInt().coerceIn(0, inputBitmap!!.height - 1)
                                                    touchX = bx
                                                    touchY = by
                                                    tappedColor = inputBitmap!!.getPixel(bx, by)
                                                }
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Image(
                                bitmap = inputBitmap!!.asImageBitmap(),
                                contentDescription = "Original",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp)),
                                contentScale = ContentScale.Fit
                            )

                            if (touchX >= 0 && touchY >= 0 && containerWidth > 0 && containerHeight > 0 && removerMode.startsWith("Chroma-key")) {
                                val rx = (touchX.toFloat() / inputBitmap!!.width.toFloat()) * containerWidth
                                val ry = (touchY.toFloat() / inputBitmap!!.height.toFloat()) * containerHeight
                                Box(
                                    modifier = Modifier
                                        .absoluteOffset(
                                            x = with(LocalDensity.current) { (rx - 24f).toDp() },
                                            y = with(LocalDensity.current) { (ry - 24f).toDp() }
                                        )
                                        .size(48.dp)
                                        .border(2.dp, Color.White, CircleShape)
                                        .padding(4.dp)
                                        .border(1.dp, AccentCyan, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                }
                            }

                            if (isProcessing) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(DeepCharcoal.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PremiumLoadingPulse(
                                        message = if (processingEngine == "Photoroom API" && cloudProgressState.isNotEmpty()) cloudProgressState else "Isolating subject...",
                                        accentColor = AccentCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (inputBitmap != null && resultBitmap == null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(20.dp)),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // 1. Processing Engine Selector
                        Text(
                            text = "Processing Engine",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf("On-Device", "Photoroom API").forEach { engine ->
                                val selected = engine == processingEngine
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .then(
                                            if (selected) {
                                                Modifier.background(Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)))
                                            } else {
                                                Modifier.background(DarkSurface)
                                            }
                                        )
                                        .pressClick { processingEngine = engine }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (engine == "On-Device") Icons.Default.Memory else Icons.Default.Cloud,
                                            contentDescription = null,
                                            tint = if (selected) Color.White else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = engine,
                                            color = if (selected) Color.White else Color.Gray,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (processingEngine == "Photoroom API") {
                            val keyReady = CloudBackendService.isPhotoroomApiKeyConfigured()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DarkSurface, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = if (keyReady) Icons.Default.Verified else Icons.Default.Key,
                                        contentDescription = null,
                                        tint = if (keyReady) AccentCyan else Color(0xFFF59E0B),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (keyReady) {
                                            "Photoroom v1/segment connected"
                                        } else {
                                            "Set PHOTOROOM_API_KEY in Secrets"
                                        },
                                        color = if (keyReady) Color.White else Color(0xFFFBBF24),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Output Backdrop",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    null to "Transparent",
                                    "FFFFFF" to "White",
                                    "0F172A" to "Charcoal"
                                ).forEach { (hexVal, label) ->
                                    val selected = photoroomBgColor == hexVal
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) AccentCyan.copy(alpha = 0.15f) else DarkSurface)
                                            .border(
                                                1.dp,
                                                if (selected) AccentCyan else BorderColor.copy(alpha = 0.5f),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { photoroomBgColor = hexVal }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) AccentCyan else Color.LightGray,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 11.sp
                                            )
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "HD Edge Precision",
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                                Switch(
                                    checked = photoroomHdRemoval,
                                    onCheckedChange = { photoroomHdRemoval = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = AccentCyan,
                                        checkedTrackColor = AccentCyan.copy(alpha = 0.4f),
                                        uncheckedThumbColor = Color.Gray,
                                        uncheckedTrackColor = Color.DarkGray
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Auto-Crop to Subject",
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                )
                                Switch(
                                    checked = photoroomCrop,
                                    onCheckedChange = { photoroomCrop = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = AccentCyan,
                                        checkedTrackColor = AccentCyan.copy(alpha = 0.4f),
                                        uncheckedThumbColor = Color.Gray,
                                        uncheckedTrackColor = Color.DarkGray
                                    )
                                )
                            }
                        } else {
                            // 2. Background Removal Mode Selector (On-Device)
                            Text(
                                text = "Removal Mode (Isolate Target)",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            val modes = listOf(
                                "Auto" to "Subject ML",
                                "Chroma-key (Global)" to "Target Color",
                                "Chroma-key (Connected)" to "Contiguous",
                                "Corner-based" to "Boundary Color"
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                modes.chunked(2).forEach { rowModes ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        rowModes.forEach { (modeVal, label) ->
                                            val selected = removerMode == modeVal
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (selected) AccentCyan.copy(alpha = 0.15f) else DarkSurface)
                                                    .border(
                                                        1.dp,
                                                        if (selected) AccentCyan else BorderColor.copy(alpha = 0.5f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        removerMode = modeVal
                                                        if (modeVal.startsWith("Chroma-key") && touchX == -1) {
                                                            touchX = inputBitmap!!.width / 2
                                                            touchY = inputBitmap!!.height / 2
                                                            tappedColor = inputBitmap!!.getPixel(touchX, touchY)
                                                        }
                                                    }
                                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (selected) AccentCyan else Color.LightGray,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                        fontSize = 11.sp
                                                    ),
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            if (removerMode.startsWith("Chroma-key")) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DarkSurface, RoundedCornerShape(8.dp))
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "Tip: Tap on the photo above to pick exactly what to remove.",
                                            color = Color.LightGray,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp)
                                        )
                                        tappedColor?.let { colorInt ->
                                            val red = (colorInt shr 16) and 0xff
                                            val green = (colorInt shr 8) and 0xff
                                            val blue = colorInt and 0xff
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(top = 4.dp)
                                            ) {
                                                Text(
                                                    text = "Target Color: RGB($red, $green, $blue)",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .background(Color(colorInt), CircleShape)
                                                        .border(1.dp, Color.White, CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (removerMode == "Auto") {
                                Text(
                                    text = "Isolates people, pets, products & objects on-device using ML Subject Segmentation.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            } else if (removerMode == "Corner-based") {
                                Text(
                                    text = "Removes colors matching the 4 corners of the photo. Ideal for studio/solid backdrops.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }

                            // 3. Tolerance Slider
                            if (removerMode != "Auto") {
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Removal Sensitivity / Tolerance",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${tolerance.toInt()}",
                                        color = AccentCyan,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Slider(
                                    value = tolerance,
                                    onValueChange = { tolerance = it },
                                    valueRange = 10f..150f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = AccentCyan,
                                        activeTrackColor = AccentCyan,
                                        inactiveTrackColor = Color.DarkGray
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(24.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Action section
            if (inputBitmap == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)))
                            .clickable { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.PhotoLibrary, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gallery", color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkSurface)
                            .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(16.dp))
                            .clickable { cameraLauncher.launch() },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.PhotoCamera, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Camera", color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            } else {
                if (resultBitmap == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { 
                                inputBitmap = null
                                resultBitmap = null
                                touchX = -1
                                touchY = -1
                                tappedColor = null
                            },
                            modifier = Modifier.height(54.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.Gray),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Clear")
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .pressScale()
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (isProcessing) {
                                        Modifier.background(Color.Gray.copy(alpha = 0.5f))
                                    } else {
                                        Modifier.background(Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPinkEnd)))
                                    }
                                )
                                .clickable(enabled = !isProcessing) {
                                    if (usesLeft <= 0 && !isPremium) {
                                        // Limit exhausted block
                                        hasError = "LIMIT"
                                        return@clickable
                                    }
                                    
                                    if (processingEngine == "Photoroom API" && !CloudBackendService.isPhotoroomApiKeyConfigured()) {
                                        photoroomErrorMessage = "PHOTOROOM_API_KEY is not set yet. Add your Photoroom API key in the AI Studio Secrets panel, or run On-Device Subject ML instead."
                                        return@clickable
                                    }

                                    isProcessing = true
                                    scope.launch {
                                        // Consume daily allotment limit
                                        if (viewModel.checkAndConsumeLimit("remover")) {
                                            if (processingEngine == "Photoroom API") {
                                                CloudBackendService.removeBackgroundCloud(
                                                    context = context,
                                                    input = inputBitmap!!,
                                                    hdRemoval = photoroomHdRemoval,
                                                    bgColorHex = photoroomBgColor,
                                                    cropToSubject = photoroomCrop
                                                ).collect { progress ->
                                                    when (progress) {
                                                        is CloudBackendService.BackendProgress.Uploading -> {
                                                            cloudProgressState = "Uploading to Photoroom (${progress.progress}%)..."
                                                        }
                                                        is CloudBackendService.BackendProgress.Processing -> {
                                                            cloudProgressState = progress.message
                                                        }
                                                        is CloudBackendService.BackendProgress.Downloading -> {
                                                            cloudProgressState = "Downloading PNG (${progress.progress}%)..."
                                                        }
                                                        is CloudBackendService.BackendProgress.Success -> {
                                                            resultBitmap = progress.result
                                                            isProcessing = false
                                                            cloudProgressState = ""
                                                            viewModel.saveCreation(
                                                                bitmap = progress.result,
                                                                tool = "remover",
                                                                title = "Photoroom Cutout",
                                                                engineName = "Photoroom API",
                                                                parametersSummary = "HD: $photoroomHdRemoval • Crop: $photoroomCrop • Bg: ${photoroomBgColor ?: "Transparent"}",
                                                                sourceBitmap = inputBitmap
                                                            )
                                                            viewModel.incrementActionAndShowInterstitial {
                                                                Toast.makeText(context, "Background removed via Photoroom!", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                        is CloudBackendService.BackendProgress.Error -> {
                                                            isProcessing = false
                                                            cloudProgressState = ""
                                                            photoroomErrorMessage = progress.message
                                                        }
                                                    }
                                                }
                                            } else {
                                                val output = OnDeviceRemover.removeBackground(
                                                    context = context,
                                                    inputBitmap = inputBitmap!!,
                                                    mode = removerMode,
                                                    tolerance = tolerance.toInt(),
                                                    targetColor = tappedColor,
                                                    touchX = touchX,
                                                    touchY = touchY
                                                )
                                                resultBitmap = output
                                                isProcessing = false
                                                viewModel.saveCreation(
                                                    bitmap = output,
                                                    tool = "remover",
                                                    title = "Cutout ($removerMode)",
                                                    engineName = "On-Device ML Kit",
                                                    parametersSummary = "Mode: $removerMode • Tolerance: ${tolerance.toInt()}",
                                                    sourceBitmap = inputBitmap
                                                )

                                                // Accumulate Actions for Interstitial Ad
                                                viewModel.incrementActionAndShowInterstitial {
                                                    Toast.makeText(context, "Background removed successfully!", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            isProcessing = false
                                            hasError = "LIMIT"
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Remove Background", color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                } else {
                    // Actions after processing: save / share / retake / brush refine
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Brush Refine Button (Full Width Accent)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .pressScale()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(listOf(AccentCyan, AccentTeal)))
                                .clickable {
                                    refinementBitmap = resultBitmap!!.copy(Bitmap.Config.ARGB_8888, true)
                                    undoStack.clear()
                                    redoStack.clear()
                                    isRefining = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Brush, contentDescription = null, tint = Color.Black)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Manual Brush Refiner", color = Color.Black, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .pressScale()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DarkSurface)
                                    .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(14.dp))
                                    .clickable {
                                        inputBitmap = null
                                        resultBitmap = null
                                        touchX = -1
                                        touchY = -1
                                        tappedColor = null
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retake", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(54.dp)
                                    .pressScale()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)))
                                    .clickable {
                                        val savedFile = FileManager.saveBitmapToStorage(
                                            context = context,
                                            bitmap = resultBitmap!!,
                                            fileName = "Background_Removed_${System.currentTimeMillis()}.png"
                                        )
                                        if (savedFile != null) {
                                            Toast.makeText(context, "Saved to Pictures!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.Download, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save File", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .pressScale()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(DarkSurface)
                                    .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                                    .clickable {
                                        scope.launch {
                                            val f = FileManager.saveBitmapToStorage(
                                                context = context,
                                                bitmap = resultBitmap!!,
                                                fileName = "Share_Remover_Image.png"
                                            )
                                            if (f != null) {
                                                FileManager.shareImage(context, f)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

            // Exhausted Limit Dialog Option
            if (hasError == "LIMIT") {
                AlertDialog(
                    onDismissRequest = { hasError = null },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Usage Limit Reached")
                        }
                    },
                    text = {
                        Text("You've completed your 5 daily background removals. Unlock endless attempts instantly!")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                hasError = null
                                onNavigateToPremium()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                        ) {
                            Text("Unlock Premium", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                hasError = null
                                // Watch rewarded ad to earn extra +3 uses
                                viewModel.startRewardedAd {
                                    Toast.makeText(context, "Earned +3 free actions!", Toast.LENGTH_SHORT).show()
                                }
                             },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF00C853))
                        ) {
                            Icon(imageVector = Icons.Default.PlayCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Watch ad +3 plays")
                        }
                    },
                    containerColor = CardSurface,
                    titleContentColor = Color.White,
                    textContentColor = Color.LightGray
                )
            }

            // Photoroom API error / missing key dialog
            photoroomErrorMessage?.let { errMsg ->
                AlertDialog(
                    onDismissRequest = { photoroomErrorMessage = null },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.CloudOff, contentDescription = null, tint = AccentPink)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Photoroom Backend")
                        }
                    },
                    text = {
                        Text(errMsg)
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                photoroomErrorMessage = null
                                processingEngine = "On-Device"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                        ) {
                            Text("Use On-Device", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { photoroomErrorMessage = null },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.LightGray)
                        ) {
                            Text("Dismiss")
                        }
                    },
                    containerColor = CardSurface,
                    titleContentColor = Color.White,
                    textContentColor = Color.LightGray
                )
            }
        }
    }
}

// Support definitions for manual brush refinement
data class BrushStroke(
    val points: List<Pair<Float, Float>>,
    val isErase: Boolean,
    val brushSize: Float
)

@Composable
fun CheckerboardBackground(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val sizePx = 14.dp.toPx()
        val numCols = (size.width / sizePx).toInt() + 1
        val numRows = (size.height / sizePx).toInt() + 1
        for (col in 0 until numCols) {
            for (row in 0 until numRows) {
                val color = if ((col + row) % 2 == 0) Color(0xFF1E293B) else Color(0xFF0F172A)
                drawRect(
                    color = color,
                    topLeft = androidx.compose.ui.geometry.Offset(col * sizePx, row * sizePx),
                    size = androidx.compose.ui.geometry.Size(sizePx, sizePx)
                )
            }
        }
    }
}

fun drawSegmentOnBitmap(
    bitmap: Bitmap,
    fromX: Float,
    fromY: Float,
    toX: Float,
    toY: Float,
    isErase: Boolean,
    brushSize: Float,
    sourceBitmap: Bitmap
) {
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        strokeWidth = brushSize
    }

    if (isErase) {
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    } else {
        val shader = android.graphics.BitmapShader(
            sourceBitmap,
            android.graphics.Shader.TileMode.CLAMP,
            android.graphics.Shader.TileMode.CLAMP
        )
        paint.shader = shader
    }

    canvas.drawLine(fromX, fromY, toX, toY, paint)
}

fun drawPointsStroke(
    canvas: android.graphics.Canvas,
    points: List<Pair<Float, Float>>,
    isErase: Boolean,
    brushSize: Float,
    sourceBitmap: Bitmap
) {
    if (points.isEmpty()) return
    val path = android.graphics.Path()
    path.moveTo(points[0].first, points[0].second)
    for (i in 1 until points.size) {
        path.lineTo(points[i].first, points[i].second)
    }

    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        strokeWidth = brushSize
    }

    if (isErase) {
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    } else {
        val shader = android.graphics.BitmapShader(
            sourceBitmap,
            android.graphics.Shader.TileMode.CLAMP,
            android.graphics.Shader.TileMode.CLAMP
        )
        paint.shader = shader
    }

    canvas.drawPath(path, paint)
}
