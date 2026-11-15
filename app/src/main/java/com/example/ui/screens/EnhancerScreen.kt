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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.shape.CircleShape
import com.example.features.enhancer.OnDevicePhotoEnhancer
import com.example.data.api.CloudBackendService
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.StudioViewModel
import com.example.util.FileManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancerScreen(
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

    // Sliders & Toggles
    var selectedLevel by remember { mutableStateOf("Medium") } // "Light", "Medium", "Strong"
    var photoroomMode by remember { mutableStateOf("Auto Relight") } // "Auto Relight", "Color True", "Portrait Fix", "4x Upscale"
    var upscaleSlowModel by remember { mutableStateOf(false) }
    var photoroomErrorMessage by remember { mutableStateOf<String?>(null) }

    val usesLeft = viewModel.getUsageLeft("enhancer")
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
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Photo Enhancer", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = Color.White)) },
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
                        imageVector = Icons.Default.LensBlur,
                        contentDescription = null,
                        tint = AccentPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Daily Free Allotment (Enhancer)",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    text = if (isPremium) "Pro Unlimited" else "$usesLeft uses left",
                    color = AccentPurple,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main display canvas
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
                            text = "Take a photo or upload an image to upscale quality, sharpen blurred details and boost colors.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    if (resultBitmap != null) {
                        BeforeAfterSlider(
                            beforeBitmap = inputBitmap!!,
                            afterBitmap = resultBitmap!!,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = inputBitmap!!.asImageBitmap(),
                                contentDescription = "Original",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp)),
                                contentScale = ContentScale.Fit
                            )

                            if (isProcessing) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(DeepCharcoal.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PremiumLoadingPulse(
                                        message = if (processingEngine == "Photoroom API" && cloudProgressState.isNotEmpty()) cloudProgressState else "Upscaling & Sharpening...",
                                        accentColor = AccentPurple
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Controls card (Engine + Mode/Level)
            if (inputBitmap != null && resultBitmap == null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(20.dp)),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (keyReady) Icons.Default.Verified else Icons.Default.Key,
                                    contentDescription = null,
                                    tint = if (keyReady) AccentCyan else Color(0xFFF59E0B),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (keyReady) {
                                        "Photoroom v2/edit connected"
                                    } else {
                                        "Set PHOTOROOM_API_KEY in Secrets"
                                    },
                                    color = if (keyReady) Color.White else Color(0xFFFBBF24),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "Photoroom AI Mode",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 6.dp)
                            )

                            val modes = listOf("Auto Relight", "Color True", "Portrait Fix", "4x Upscale")
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                modes.chunked(2).forEach { rowModes ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        rowModes.forEach { mode ->
                                            val selected = photoroomMode == mode
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (selected) AccentPurple.copy(alpha = 0.2f) else DarkSurface)
                                                    .border(
                                                        1.dp,
                                                        if (selected) AccentPurple else BorderColor.copy(alpha = 0.5f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable { photoroomMode = mode }
                                                    .padding(vertical = 9.dp, horizontal = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = mode,
                                                    color = if (selected) Color.White else Color.LightGray,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                        fontSize = 11.sp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (photoroomMode == "4x Upscale") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "High-Detail Slow Model",
                                            color = Color.LightGray,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Text(
                                            text = if (upscaleSlowModel) "Max 512px input -> 2048px 4x" else "Fast model: max 1000px -> 4000px",
                                            color = TextSecondary,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp)
                                        )
                                    }
                                    Switch(
                                        checked = upscaleSlowModel,
                                        onCheckedChange = { upscaleSlowModel = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = AccentPurple,
                                            checkedTrackColor = AccentPurple.copy(alpha = 0.4f),
                                            uncheckedThumbColor = Color.Gray,
                                            uncheckedTrackColor = Color.DarkGray
                                        )
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Enhancement Level",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf("Light", "Medium", "Strong").forEach { level ->
                                    val selected = level == selectedLevel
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
                                            .pressClick { selectedLevel = level }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = level,
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Action section buttons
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
                                        hasError = "LIMIT"
                                        return@clickable
                                    }

                                    if (processingEngine == "Photoroom API" && !CloudBackendService.isPhotoroomApiKeyConfigured()) {
                                        photoroomErrorMessage = "PHOTOROOM_API_KEY is not set yet. Add your Photoroom API key in the AI Studio Secrets panel, or run On-Device enhancement instead."
                                        return@clickable
                                    }

                                    isProcessing = true
                                    scope.launch {
                                        // Consume daily allotment limit
                                        if (viewModel.checkAndConsumeLimit("enhancer")) {
                                            if (processingEngine == "Photoroom API") {
                                                CloudBackendService.enhanceImageCloud(
                                                    context = context,
                                                    input = inputBitmap!!,
                                                    level = selectedLevel,
                                                    photoroomMode = photoroomMode,
                                                    upscaleSlowModel = upscaleSlowModel
                                                ).collect { progress ->
                                                    when (progress) {
                                                        is CloudBackendService.BackendProgress.Uploading -> {
                                                            cloudProgressState = "Uploading to Photoroom (${progress.progress}%)..."
                                                        }
                                                        is CloudBackendService.BackendProgress.Processing -> {
                                                            cloudProgressState = progress.message
                                                        }
                                                        is CloudBackendService.BackendProgress.Downloading -> {
                                                            cloudProgressState = "Downloading (${progress.progress}%)..."
                                                        }
                                                        is CloudBackendService.BackendProgress.Success -> {
                                                            resultBitmap = progress.result
                                                            isProcessing = false
                                                            cloudProgressState = ""
                                                            viewModel.saveCreation(
                                                                bitmap = progress.result,
                                                                tool = "enhancer",
                                                                title = "UHD ($photoroomMode)",
                                                                engineName = "Photoroom API",
                                                                parametersSummary = "Mode: $photoroomMode • Slow Upscale: $upscaleSlowModel",
                                                                sourceBitmap = inputBitmap
                                                            )
                                                            viewModel.incrementActionAndShowInterstitial {
                                                                Toast.makeText(context, "Image enhanced via Photoroom!", Toast.LENGTH_SHORT).show()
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
                                                val enhancer = OnDevicePhotoEnhancer()
                                                val output = enhancer.enhanceImage(context, inputBitmap!!, selectedLevel)
                                                resultBitmap = output
                                                isProcessing = false
                                                viewModel.saveCreation(
                                                    bitmap = output,
                                                    tool = "enhancer",
                                                    title = "Enhanced ($selectedLevel)",
                                                    engineName = "On-Device Enhancer",
                                                    parametersSummary = "Level: $selectedLevel Detail & Tone Pass",
                                                    sourceBitmap = inputBitmap
                                                )

                                                // Interstitial Ad trigger on action completed
                                                viewModel.incrementActionAndShowInterstitial {
                                                    Toast.makeText(context, "Image enhanced successfully!", Toast.LENGTH_SHORT).show()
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
                                Text("Enhance Photo", color = Color.White, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                                        fileName = "Photo_Enhanced_${System.currentTimeMillis()}.jpg",
                                        format = Bitmap.CompressFormat.JPEG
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
                                            fileName = "Share_Enhanced_Image.jpg",
                                            format = Bitmap.CompressFormat.JPEG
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
                        Text("You've processed your 3 daily photo enhancements. Unlock endless processing instantly!")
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
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                        ) {
                            Text("Use On-Device", color = Color.White, fontWeight = FontWeight.Bold)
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
