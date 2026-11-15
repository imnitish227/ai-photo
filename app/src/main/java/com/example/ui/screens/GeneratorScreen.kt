package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Crop75
import androidx.compose.material.icons.filled.CropLandscape
import androidx.compose.material.icons.filled.CropPortrait
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.PremiumLoadingPulse
import com.example.ui.components.pressClick
import com.example.ui.components.pressScale
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPink
import com.example.ui.theme.BorderColor
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.GradientPinkEnd
import com.example.ui.theme.GradientPinkStart
import com.example.ui.theme.GradientPurpleEnd
import com.example.ui.theme.GradientPurpleStart
import com.example.ui.theme.SemanticError
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AiImageUiState
import com.example.ui.viewmodel.StudioViewModel
import com.example.util.FileManager
import kotlinx.coroutines.launch

private enum class ImageStudioMode(val label: String) {
    CREATE("Create Image"),
    EDIT("Edit Photo")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneratorScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToPremium: () -> Unit,
    onNavigateToTranscribe: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var studioMode by remember { mutableStateOf(ImageStudioMode.CREATE) }
    var promptText by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf("Realistic") }
    var selectedAspect by remember { mutableStateOf("1:1") }
    var sourceEditBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val presetStyles = listOf("Realistic", "Anime", "3D Render", "Sketch", "Cyberpunk", "Watercolor")
    val aspectRatios = listOf("1:1", "16:9", "9:16", "4:3")

    val aiState by viewModel.aiImageUiState.collectAsStateWithLifecycle()
    val pendingPrompt by viewModel.pendingGeneratorPrompt.collectAsStateWithLifecycle()
    val pendingEditBmp by viewModel.pendingEditBitmap.collectAsStateWithLifecycle()
    val galleryVariations = remember { mutableStateListOf<Bitmap>() }
    var selectedVariationBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showLimitDialog by remember { mutableStateOf(false) }

    val usesLeft = viewModel.getUsageLeft("generator")
    val isPremium by viewModel.isPremium.collectAsState()

    // Consume voice transcript prompt or 3D scene snapshot when navigating into Image Studio.
    LaunchedEffect(pendingPrompt, pendingEditBmp) {
        viewModel.consumePendingGeneratorPrompt()?.let { handedPrompt ->
            promptText = handedPrompt
        }
        viewModel.consumePendingEditBitmap()?.let { handedBitmap ->
            sourceEditBitmap = handedBitmap
            studioMode = ImageStudioMode.EDIT
            selectedVariationBitmap = null
            viewModel.resetAiImageUiState()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val loaded = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(context.contentResolver, uri)
                    ) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
            if (loaded != null) {
                sourceEditBitmap = loaded
                studioMode = ImageStudioMode.EDIT
                selectedVariationBitmap = null
                viewModel.resetAiImageUiState()
            } else {
                Toast.makeText(context, "Unable to decode selected image.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun triggerGenerateOrEdit() {
        val cleanPrompt = promptText.trim()
        if (cleanPrompt.isEmpty()) {
            Toast.makeText(
                context,
                if (studioMode == ImageStudioMode.EDIT) "Describe the edit you want!" else "Please enter an image prompt first!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (studioMode == ImageStudioMode.EDIT && sourceEditBitmap == null) {
            Toast.makeText(context, "Select a photo to edit first.", Toast.LENGTH_SHORT).show()
            return
        }

        if (usesLeft <= 0 && !isPremium) {
            showLimitDialog = true
            return
        }

        if (!viewModel.checkAndConsumeLimit("generator")) {
            showLimitDialog = true
            return
        }

        selectedVariationBitmap = null
        val onResultReady: (Bitmap) -> Unit = { result ->
            selectedVariationBitmap = result
            galleryVariations.add(0, result)
            if (galleryVariations.size > 4) {
                galleryVariations.removeAt(galleryVariations.lastIndex)
            }
            viewModel.saveCreation(
                bitmap = result,
                tool = "generator",
                prompt = cleanPrompt,
                title = cleanPrompt.take(32),
                engineName = "gemini-nano-banana-2.1",
                parametersSummary = if (studioMode == ImageStudioMode.EDIT) {
                    "Mode: Edit Photo • Aspect: $selectedAspect"
                } else {
                    "Mode: Create • Style: $selectedPreset • Aspect: $selectedAspect"
                },
                sourceBitmap = if (studioMode == ImageStudioMode.EDIT) sourceEditBitmap else null
            )
            viewModel.incrementActionAndShowInterstitial {
                Toast.makeText(
                    context,
                    if (studioMode == ImageStudioMode.EDIT) "Image edited successfully!" else "AI image created!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        if (studioMode == ImageStudioMode.EDIT && sourceEditBitmap != null) {
            viewModel.editArtworkStatefully(
                inputBitmap = sourceEditBitmap!!,
                editInstruction = cleanPrompt,
                aspectRatio = selectedAspect,
                onSuccess = onResultReady
            )
        } else {
            viewModel.generateArtworkStatefully(
                prompt = cleanPrompt,
                style = selectedPreset,
                aspectRatio = selectedAspect,
                onSuccess = onResultReady
            )
        }
    }

    val displayedOutputBitmap = selectedVariationBitmap ?: (aiState as? AiImageUiState.Success)?.bitmap
    val isLoading = aiState is AiImageUiState.Loading

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "AI Image Studio",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "gemini-nano-banana-2.1",
                            style = MaterialTheme.typography.labelSmall.copy(color = AccentPink)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("generator_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNavigateToTranscribe,
                        modifier = Modifier.testTag("generator_voice_prompt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice Dictate Prompt",
                            tint = AccentCyan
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Create vs Edit mode selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ImageStudioMode.entries.forEach { mode ->
                    val active = studioMode == mode
                    Surface(
                        onClick = {
                            if (!isLoading) {
                                studioMode = mode
                                selectedVariationBitmap = null
                                viewModel.resetAiImageUiState()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) AccentPink.copy(alpha = 0.22f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (active) AccentPink else Color.Transparent),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("image_studio_tab_${mode.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (mode == ImageStudioMode.CREATE) Icons.Default.Palette else Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                tint = if (active) AccentPink else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = mode.label,
                                color = if (active) Color.White else TextSecondary,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            // Usage limit indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = AccentPink,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Daily Free Allotment",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    text = if (isPremium) "Pro Unlimited" else "$usesLeft uses left",
                    color = AccentPink,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Photo picker bar when in Edit Photo mode
            if (studioMode == ImageStudioMode.EDIT) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, BorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DarkSurface)
                                .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("edit_source_photo_picker"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (sourceEditBitmap != null) {
                                Image(
                                    bitmap = sourceEditBitmap!!.asImageBitmap(),
                                    contentDescription = "Source photo to edit",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = "Choose photo",
                                    tint = AccentCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (sourceEditBitmap != null) "Source Photo Loaded" else "Pick a Photo to Edit",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Choose from device gallery or edit an existing creation.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text(
                                text = if (sourceEditBitmap != null) "Change" else "Choose",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Prompt input field
            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                placeholder = {
                    Text(
                        text = if (studioMode == ImageStudioMode.EDIT) {
                            "Describe how to edit this photo (e.g., neon studio background)..."
                        } else {
                            "Describe what you want to create (or tap mic to dictate)..."
                        },
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .testTag("generator_prompt_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = CardSurface,
                    unfocusedContainerColor = CardSurface,
                    focusedBorderColor = AccentPink,
                    unfocusedBorderColor = BorderColor
                ),
                shape = RoundedCornerShape(16.dp),
                maxLines = 3,
                trailingIcon = {
                    if (promptText.isNotEmpty()) {
                        IconButton(onClick = { promptText = "" }) {
                            Icon(imageVector = Icons.Default.Cancel, contentDescription = "Clear prompt", tint = Color.Gray)
                        }
                    }
                }
            )

            // Main Output Canvas (Idle / Loading / Success / Error — zero mock fallback)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .border(
                        width = 1.dp,
                        color = if (aiState is AiImageUiState.Error) SemanticError else BorderColor,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardSurface),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> {
                        PremiumLoadingPulse(
                            message = if (studioMode == ImageStudioMode.EDIT) {
                                "Editing with gemini-nano-banana-2.1 (30-60s)..."
                            } else {
                                "Synthesizing with gemini-nano-banana-2.1 (30-60s)..."
                            },
                            accentColor = AccentPink
                        )
                    }

                    displayedOutputBitmap != null -> {
                        Image(
                            bitmap = displayedOutputBitmap.asImageBitmap(),
                            contentDescription = "AI Studio Image Result",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    aiState is AiImageUiState.Error -> {
                        val errorMessage = (aiState as AiImageUiState.Error).message
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .padding(20.dp)
                                .testTag("generator_error_box")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = SemanticError,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Generation Error",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = errorMessage,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { triggerGenerateOrEdit() },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPink)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(AccentPink.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (studioMode == ImageStudioMode.EDIT) Icons.Default.AutoFixHigh else Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AccentPink,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (studioMode == ImageStudioMode.EDIT) "AI Photo Editor Canvas" else "AI Imagination Canvas",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (studioMode == ImageStudioMode.EDIT) {
                                    "Pick a source photo and enter an edit instruction."
                                } else {
                                    "Your Firebase AI Logic creations will appear here."
                                },
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Recent session variations strip
            if (galleryVariations.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Session Variations (1–4)",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(galleryVariations) { bmp ->
                            val selection = bmp == displayedOutputBitmap
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Variation Thumbnail",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (selection) 2.dp else 1.dp,
                                        color = if (selection) AccentPink else BorderColor,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .pressClick { selectedVariationBitmap = bmp },
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }
            }

            // Presets (Create mode) & Aspect Ratio selectors
            if (!isLoading) {
                if (studioMode == ImageStudioMode.CREATE) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Visual Style Preset",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(presetStyles) { preset ->
                                val active = preset == selectedPreset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .then(
                                            if (active) {
                                                Modifier.background(Brush.horizontalGradient(listOf(GradientPinkStart, GradientPinkEnd)))
                                            } else {
                                                Modifier.background(DarkSurface).border(1.dp, BorderColor, RoundedCornerShape(20.dp))
                                            }
                                        )
                                        .pressClick { selectedPreset = preset }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Aspect Ratio",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        aspectRatios.forEach { aspect ->
                            val active = aspect == selectedAspect
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (active) {
                                            Modifier.background(Brush.horizontalGradient(listOf(GradientPinkStart, GradientPinkEnd)))
                                        } else {
                                            Modifier.background(DarkSurface).border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                                        }
                                    )
                                    .pressClick { selectedAspect = aspect }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = when (aspect) {
                                            "16:9" -> Icons.Default.CropLandscape
                                            "9:16" -> Icons.Default.CropPortrait
                                            "4:3" -> Icons.Default.Crop75
                                            else -> Icons.Default.CropSquare
                                        },
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = aspect,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons (Create/Edit + Save/Edit Output/Share)
            val canTrigger = !isLoading && promptText.isNotBlank() &&
                (studioMode == ImageStudioMode.CREATE || sourceEditBitmap != null)

            if (displayedOutputBitmap == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .pressScale()
                        .clip(RoundedCornerShape(16.dp))
                        .then(
                            if (canTrigger) {
                                Modifier.background(Brush.horizontalGradient(listOf(GradientPinkStart, GradientPinkEnd)))
                            } else {
                                Modifier.background(DarkSurface).border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                            }
                        )
                        .clickable(enabled = canTrigger) { triggerGenerateOrEdit() }
                        .testTag("generator_submit_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (studioMode == ImageStudioMode.EDIT) Icons.Default.AutoFixHigh else Icons.Default.Brush,
                            contentDescription = null,
                            tint = if (canTrigger) Color.White else Color.Gray.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (studioMode == ImageStudioMode.EDIT) "Apply AI Edit" else "Generate Image",
                            color = if (canTrigger) Color.White else Color.Gray.copy(alpha = 0.5f),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DarkSurface)
                            .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(14.dp))
                            .clickable(enabled = !isLoading) { triggerGenerateOrEdit() },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Loop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Regen", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)))
                            .clickable {
                                sourceEditBitmap = displayedOutputBitmap
                                studioMode = ImageStudioMode.EDIT
                                selectedVariationBitmap = null
                                viewModel.resetAiImageUiState()
                                Toast.makeText(context, "Loaded output as Edit source!", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.AutoFixHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Refine", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.1f)
                            .height(52.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(GradientPinkStart, GradientPinkEnd)))
                            .clickable {
                                val savedFile = FileManager.saveBitmapToStorage(
                                    context = context,
                                    bitmap = displayedOutputBitmap,
                                    fileName = "AI_Generated_${System.currentTimeMillis()}.png"
                                )
                                val exported = savedFile != null && FileManager.saveToGallery(context, savedFile)
                                Toast.makeText(
                                    context,
                                    if (exported) "Saved to Pictures/AIPhotoStudio!" else "Saved to studio cache!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .pressScale()
                            .clip(RoundedCornerShape(14.dp))
                            .background(DarkSurface)
                            .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                            .clickable {
                                scope.launch {
                                    val f = FileManager.saveBitmapToStorage(
                                        context = context,
                                        bitmap = displayedOutputBitmap,
                                        fileName = "Share_Generated_Image.png"
                                    )
                                    if (f != null) {
                                        FileManager.shareImage(context, f)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Share image", tint = Color.White)
                    }
                }
            }

            if (showLimitDialog) {
                AlertDialog(
                    onDismissRequest = { showLimitDialog = false },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = Color(0xFFF59E0B))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Usage Limit Reached")
                        }
                    },
                    text = {
                        Text("You've used your 3 daily AI image actions. Unlock unlimited studio creation or watch a short ad for +3 actions.")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showLimitDialog = false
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
                                showLimitDialog = false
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
        }
    }
}
