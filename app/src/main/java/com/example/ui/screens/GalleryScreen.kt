package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.Creation
import com.example.ui.theme.*
import com.example.ui.components.CheckerboardPattern
import com.example.ui.components.BannerAdView
import com.example.ui.viewmodel.StudioViewModel
import com.example.util.FileManager
import java.io.File
import java.text.DateFormat
import java.util.Date

private enum class GallerySectionTab(val label: String) {
    PHOTOS("Saved Photos"),
    PROJECTS("Project History")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToRemover: () -> Unit,
    onNavigateToEnhancer: () -> Unit,
    onNavigateToGenerator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val creations by viewModel.creations.collectAsStateWithLifecycle()
    val projects by viewModel.projectHistory.collectAsStateWithLifecycle()
    val totalOfflineBytes by viewModel.offlineStorageBytes.collectAsStateWithLifecycle()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var activeSectionTab by remember { mutableStateOf(GallerySectionTab.PHOTOS) }

    // Filters
    val filterOptions = listOf("All", "Remover", "Enhancer", "Generator", "Studio3D")
    var selectedFilter by remember { mutableStateOf("All") }

    // Multi-select management state
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedCreations = remember { mutableStateListOf<Creation>() }

    // Dialog preview details
    var activeCreationForDetails by remember { mutableStateOf<Creation?>(null) }

    // Filter logic
    val filteredCreations = remember(creations, selectedFilter) {
        if (selectedFilter == "All") {
            creations
        } else {
            creations.filter { it.toolType.equals(selectedFilter, ignoreCase = true) }
        }
    }

    // Handle exiting selection mode when creations list changes or is empty
    LaunchedEffect(creations) {
        if (creations.isEmpty()) {
            isSelectionMode = false
            selectedCreations.clear()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isSelectionMode) "${selectedCreations.size} Selected" else "IMAGE GALLERY",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                            fontSize = 18.sp,
                            color = Color.White
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isSelectionMode) {
                                isSelectionMode = false
                                selectedCreations.clear()
                            } else {
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("gallery_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (activeSectionTab == GallerySectionTab.PHOTOS && creations.isNotEmpty()) {
                        if (isSelectionMode) {
                            TextButton(
                                onClick = {
                                    if (selectedCreations.size == filteredCreations.size) {
                                        selectedCreations.clear()
                                    } else {
                                        selectedCreations.clear()
                                        selectedCreations.addAll(filteredCreations)
                                    }
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = AccentCyan)
                            ) {
                                Text(
                                    text = if (selectedCreations.size == filteredCreations.size) "Deselect All" else "Select All",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            IconButton(onClick = { isSelectionMode = true }) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Manage creations",
                                    tint = AccentCyan
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepCharcoal)
            )
        },
        containerColor = DeepCharcoal,
        bottomBar = {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Surface(
                    color = Color(0xFF1E1E1E), // DarkSurface background
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = Color(0xFF334155).copy(alpha = 0.5f),
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                isSelectionMode = false
                                selectedCreations.clear()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray)
                        ) {
                            Text("Cancel", color = Color.White)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Share selections
                            IconButton(
                                onClick = {
                                    if (selectedCreations.isNotEmpty()) {
                                        // Share first selected as primary
                                        val first = selectedCreations.first()
                                        val file = File(first.filePath)
                                        if (file.exists()) {
                                            FileManager.shareImage(context, file)
                                        }
                                    }
                                },
                                enabled = selectedCreations.isNotEmpty(),
                                modifier = Modifier
                                    .background(
                                        if (selectedCreations.isNotEmpty()) AccentCyan.copy(alpha = 0.15f) else Color.DarkGray.copy(alpha = 0.3f),
                                        CircleShape
                                    )
                                    .size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share creation",
                                    tint = if (selectedCreations.isNotEmpty()) AccentCyan else Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Download selections
                            IconButton(
                                onClick = {
                                    if (selectedCreations.isNotEmpty()) {
                                        var successCount = 0
                                        selectedCreations.forEach { creation ->
                                            val file = File(creation.filePath)
                                            if (file.exists() && FileManager.saveToGallery(context, file)) {
                                                successCount++
                                            }
                                        }
                                        if (successCount > 0) {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Saved $successCount image(s) to Gallery/Pictures!",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Failed to save image(s).",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        isSelectionMode = false
                                        selectedCreations.clear()
                                    }
                                },
                                enabled = selectedCreations.isNotEmpty(),
                                modifier = Modifier
                                    .background(
                                        if (selectedCreations.isNotEmpty()) AccentPurple.copy(alpha = 0.15f) else Color.DarkGray.copy(alpha = 0.3f),
                                        CircleShape
                                    )
                                    .size(48.dp)
                                    .testTag("gallery_bulk_download_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download creations",
                                    tint = if (selectedCreations.isNotEmpty()) AccentPurple else Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Delete selections
                            IconButton(
                                onClick = {
                                    if (selectedCreations.isNotEmpty()) {
                                        selectedCreations.forEach {
                                            viewModel.deleteCreationFromStore(it)
                                        }
                                        selectedCreations.clear()
                                        isSelectionMode = false
                                    }
                                },
                                enabled = selectedCreations.isNotEmpty(),
                                modifier = Modifier
                                    .background(
                                        if (selectedCreations.isNotEmpty()) Color.Red.copy(alpha = 0.15f) else Color.DarkGray.copy(alpha = 0.3f),
                                        CircleShape
                                    )
                                    .size(48.dp),
                                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.Red)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete items",
                                    tint = if (selectedCreations.isNotEmpty()) Color.Red else Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(DeepCharcoal)
        ) {
            BannerAdView(isPremium = isPremium)

            // Offline Room Database Section Tabs (Saved Photos vs Project History)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurface)
                    .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GallerySectionTab.entries.forEach { tab ->
                    val active = activeSectionTab == tab
                    Surface(
                        onClick = {
                            activeSectionTab = tab
                            if (tab == GallerySectionTab.PROJECTS) {
                                isSelectionMode = false
                                selectedCreations.clear()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) AccentPurple.copy(alpha = 0.22f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (active) AccentPurple else Color.Transparent),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("gallery_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (tab == GallerySectionTab.PHOTOS) Icons.Default.Collections else Icons.Default.History,
                                contentDescription = null,
                                tint = if (active) AccentCyan else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (tab == GallerySectionTab.PROJECTS) "${tab.label} (${projects.size})" else "${tab.label} (${creations.size})",
                                color = if (active) Color.White else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (activeSectionTab == GallerySectionTab.PROJECTS) {
                ProjectHistoryContent(
                    projects = projects,
                    totalOfflineBytes = totalOfflineBytes,
                    onTogglePin = { viewModel.toggleProjectPin(it) },
                    onEditDetails = { id, title, notes ->
                        viewModel.updateProjectDetails(id, title, notes)
                    },
                    onReopenInStudio = { project ->
                        if (viewModel.loadOfflineProjectForEditing(project)) {
                            onNavigateToGenerator()
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                "Offline project file could not be loaded.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDeleteProject = { viewModel.deleteProjectFromHistory(it) },
                    modifier = Modifier.weight(1f)
                )
            } else {
            // Filtering Chips Row
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(filterOptions) { option ->
                    val isSelected = selectedFilter == option
                    val activeColor = when (option) {
                        "Remover" -> AccentCyan
                        "Enhancer" -> Color(0xFF818CF8)
                        "Generator" -> AccentPink
                        "Studio3D" -> AccentIndigo
                        else -> AccentPurple
                    }

                    Surface(
                        onClick = {
                            selectedFilter = option
                            selectedCreations.clear()
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) activeColor.copy(alpha = 0.15f) else Color(0xFF1E293B),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) activeColor else Color.Transparent
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("filter_chip_$option")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = when (option) {
                                    "Remover" -> "Backgrounds"
                                    "Enhancer" -> "Enhanced"
                                    "Generator" -> "Art"
                                    "Studio3D" -> "3D Renders"
                                    else -> "All"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isSelected) activeColor else Color.LightGray,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }

            // Central Grid Contents
            if (filteredCreations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .background(Color(0xFF1F2937), RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Collections,
                                contentDescription = null,
                                tint = AccentPurple,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Text(
                            text = "No Creations Found",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = if (selectedFilter != "All") "You don't have any saved $selectedFilter edits yet." else "Create your first masterpiece to see it saved securely in your offline list.",
                            color = Color.Gray,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        Text(
                            text = "GET CREATIVE",
                            color = Color.Gray,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            ),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onNavigateToRemover,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.FlipToBack, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Cut Background", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(
                                onClick = onNavigateToEnhancer,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.LensBlur, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Enhance Photo", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(
                                onClick = onNavigateToGenerator,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.Palette, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("AI Art Creator", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredCreations, key = { it.id }) { creation ->
                        val itemFile = File(creation.filePath)
                        if (itemFile.exists()) {
                            val isSelected = selectedCreations.contains(creation)
                            val itemBitmap = remember(creation.filePath) {
                                BitmapFactory.decodeFile(itemFile.absolutePath)
                            }

                            if (itemBitmap != null) {
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0F172A))
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) AccentCyan else Color(0xFF1E293B).copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .combinedClickable(
                                            onLongClick = {
                                                if (!isSelectionMode) {
                                                    isSelectionMode = true
                                                    selectedCreations.add(creation)
                                                }
                                            },
                                            onClick = {
                                                if (isSelectionMode) {
                                                    if (isSelected) {
                                                        selectedCreations.remove(creation)
                                                    } else {
                                                        selectedCreations.add(creation)
                                                    }
                                                } else {
                                                    activeCreationForDetails = creation
                                                }
                                            }
                                        )
                                        .testTag("gallery_item_${creation.id}")
                                ) {
                                    if (creation.toolType == "remover") {
                                        CheckerboardPattern(modifier = Modifier.fillMaxSize())
                                    }

                                    Image(
                                        bitmap = itemBitmap.asImageBitmap(),
                                        contentDescription = "Saved File",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )

                                    // Dynamic select indicators
                                    if (isSelectionMode) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    if (isSelected) AccentCyan.copy(alpha = 0.25f) else Color.Transparent
                                                )
                                        )

                                        Box(
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .align(Alignment.TopEnd)
                                                .size(22.dp)
                                                .background(
                                                    if (isSelected) AccentCyan else Color.Black.copy(alpha = 0.6f),
                                                    CircleShape
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isSelected) Color.White else Color.Gray,
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        // Visual Badge indicator of tools
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .background(
                                                    when (creation.toolType) {
                                                        "remover" -> AccentCyan
                                                        "enhancer" -> Color(0xFF818CF8)
                                                        "studio3d" -> AccentIndigo
                                                        else -> AccentPink
                                                    },
                                                    RoundedCornerShape(topStart = 6.dp, bottomEnd = 8.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        ) {
                                            Icon(
                                                imageVector = when (creation.toolType) {
                                                    "remover" -> Icons.Default.FlipToBack
                                                    "enhancer" -> Icons.Default.LensBlur
                                                    "studio3d" -> Icons.Default.ViewInAr
                                                    else -> Icons.Default.Palette
                                                },
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(10.dp)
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
        }
    }

    // High Quality Modal BottomSheet or Overlay Dialog for Details Review
    if (activeCreationForDetails != null) {
        val creation = activeCreationForDetails!!
        val file = File(creation.filePath)
        
        // Load size and resolution
        val resolutionString = remember(creation.filePath) {
            try {
                if (file.exists()) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                    "${options.outWidth} x ${options.outHeight}"
                } else {
                    "N/A"
                }
            } catch (e: Exception) {
                "Unknown"
            }
        }

        val fileSizeString = remember(creation.filePath) {
            if (file.exists()) {
                val bytes = file.length()
                if (bytes > 1024 * 1024) {
                    "%.2f MB".format(bytes / (1024f * 1024f))
                } else {
                    "${bytes / 1024} KB"
                }
            } else {
                "0 KB"
            }
        }

        AlertDialog(
            onDismissRequest = { activeCreationForDetails = null },
            title = {
                Text(
                    text = when (creation.toolType) {
                        "remover" -> "Background Cutout"
                        "enhancer" -> "Enhanced Photo UHD"
                        else -> "Generated Artwork"
                    },
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = Color.White
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (file.exists()) {
                        val bitmap = remember(creation.filePath) {
                            BitmapFactory.decodeFile(file.absolutePath)
                        }
                        if (bitmap != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0F172A)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (creation.toolType == "remover") {
                                    CheckerboardPattern(modifier = Modifier.fillMaxSize())
                                }
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Details High Res Preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Details Parameters Section
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailRow(label = "Resolution", value = resolutionString, icon = Icons.Default.CropFree)
                            DetailRow(label = "File Size", value = fileSizeString, icon = Icons.Default.SdCard)
                            DetailRow(label = "Created", value = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(creation.timestamp)), icon = Icons.Default.Event)
                            if (creation.prompt.isNotEmpty()) {
                                DetailRow(label = "Prompt", value = creation.prompt, icon = Icons.Default.ChatBubbleOutline)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Download Button
                    Button(
                        onClick = {
                            if (file.exists()) {
                                val success = FileManager.saveToGallery(context, file)
                                if (success) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Saved to public Pictures directory!",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Failed to save image.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                        modifier = Modifier.testTag("dialog_download_button")
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = "Download", tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    // Share Button
                    Button(
                        onClick = {
                            FileManager.shareImage(context, file)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                        modifier = Modifier.testTag("dialog_share_button")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Share", tint = Color.Black)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCreationFromStore(creation)
                        activeCreationForDetails = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                ) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            containerColor = Color(0xFF1E293B),
            textContentColor = Color.White
        )
    }
}

@Composable
fun DetailRow(label: String, value: String, icon: ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentPurple,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "$label:",
            color = Color.LightGray,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(80.dp)
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
