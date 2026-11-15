package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.Creation
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UserAccountUiState
import com.example.util.FileManager
import java.io.File

import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: StudioViewModel,
    onNavigateToRemover: () -> Unit,
    onNavigateToEnhancer: () -> Unit,
    onNavigateToGenerator: () -> Unit,
    onNavigateToTranscribe: () -> Unit = {},
    onNavigateTo3DStudio: () -> Unit = {},
    onNavigateToPremium: () -> Unit,
    onNavigateToGallery: () -> Unit,
    onNavigateToAuth: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val creations by viewModel.creations.collectAsStateWithLifecycle()
    val offlineProjectCount by viewModel.offlineProjectCount.collectAsStateWithLifecycle()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val accountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    var selectedCreationForDialog by remember { mutableStateOf<Creation?>(null) }

    // Scroll states and scopes
    val scrollState = rememberLazyListState()
    val rowScrollState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Scroll threshold to show the scroll-to-top FAB
    val showScrollToTop by remember {
        derivedStateOf { scrollState.firstVisibleItemIndex > 0 }
    }

    // Interactive Tool Categories filter
    var selectedToolCategory by remember { mutableStateOf("All") }

    val usesRemoverLeft = viewModel.getUsageLeft("remover")
    val usesEnhancerLeft = viewModel.getUsageLeft("enhancer")
    val usesGeneratorLeft = viewModel.getUsageLeft("generator")

    // Dynamic color fade topbar background based on scroll state
    val appBarAlpha by remember {
        derivedStateOf {
            if (scrollState.firstVisibleItemIndex > 0) {
                1f
            } else {
                val offset = scrollState.firstVisibleItemScrollOffset.toFloat()
                (offset / 250f).coerceIn(0f, 1f)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "AI PHOTO STUDIO",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp,
                                fontSize = 19.sp,
                                color = Color.White
                            )
                        )
                    }
                },
                actions = {
                    val accountLabel = when (val state = accountState) {
                        is UserAccountUiState.Registered -> state.profile.displayName.substringBefore(" ").take(10)
                        is UserAccountUiState.NeedsRegistration -> "Register"
                        else -> "Sign In"
                    }
                    Surface(
                        onClick = onNavigateToAuth,
                        shape = RoundedCornerShape(14.dp),
                        color = if (accountState is UserAccountUiState.Registered) {
                            AccentCyan.copy(alpha = 0.14f)
                        } else {
                            Color(0xFF1E293B)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (accountState is UserAccountUiState.Registered) AccentCyan.copy(alpha = 0.5f) else BorderColor
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("home_auth_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Account",
                                tint = if (accountState is UserAccountUiState.Registered) AccentCyan else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = accountLabel,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = onNavigateToPremium,
                        modifier = Modifier.testTag("home_premium_button")
                    ) {
                        Icon(
                            imageVector = if (isPremium) Icons.Default.WorkspacePremium else Icons.Default.Diamond,
                            contentDescription = "Subscription Settings",
                            tint = if (isPremium) Color(0xFFFFB300) else AccentCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = DeepCharcoal.copy(alpha = appBarAlpha)
                )
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                FloatingActionButton(
                    onClick = {
                        coroutineScope.launch {
                            scrollState.animateScrollToItem(0)
                        }
                    },
                    containerColor = AccentPurple,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("scroll_to_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Scroll to Top"
                    )
                }
            }
        },
        containerColor = DeepCharcoal
    ) { innerPadding ->
        LazyColumn(
            state = scrollState,
            modifier = modifier
                .fillMaxSize()
                .background(DeepCharcoal),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item {
                BannerAdView(isPremium = isPremium)
            }

            // Promotional membership area
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    if (!isPremium) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToPremium() },
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(GradientPurpleStart, GradientPinkEnd)
                                        )
                                    )
                                    .padding(20.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.WorkspacePremium,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "UPGRADE TO PRO STUDIO",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Black,
                                                letterSpacing = 1.sp
                                            )
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Unlock unlimited filters, high definition upscaling & remove all ads.",
                                        color = Color.White.copy(alpha = 0.9f),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 18.sp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                    contentDescription = "Go",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(18.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(AccentCyan.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WorkspacePremium,
                                        contentDescription = null,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column {
                                    Text(
                                        text = "Pro Studio Activated",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Enjoy unlimited operations with zero limits",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Categories Selector Area
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "AI Photo Studio Tools",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            fontSize = 18.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select an option below to begin editing",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(listOf("All", "Cutout", "UHD", "AI Art", "Audio", "3D")) { category ->
                            val isSelected = selectedToolCategory == category
                            val activeColor = when (category) {
                                "Cutout" -> AccentCyan
                                "UHD" -> AccentPurple
                                "AI Art" -> AccentPink
                                "Audio" -> AccentTeal
                                "3D" -> AccentIndigo
                                else -> AccentCyan
                            }

                            Surface(
                                onClick = { selectedToolCategory = category },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) activeColor.copy(alpha = 0.15f) else Color(0xFF1E293B),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) activeColor else Color.Transparent
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .testTag("tool_chip_$category")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = if (isSelected) activeColor else Color.LightGray,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic filtered Premium Tool Cards in LazyColumn
            val showRemover = selectedToolCategory == "All" || selectedToolCategory == "Cutout"
            val showEnhancer = selectedToolCategory == "All" || selectedToolCategory == "UHD"
            val showGenerator = selectedToolCategory == "All" || selectedToolCategory == "AI Art"
            val showTranscribe = selectedToolCategory == "All" || selectedToolCategory == "Audio"
            val show3DStudio = selectedToolCategory == "All" || selectedToolCategory == "3D"

            if (showRemover) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        PremiumToolCard(
                            title = "Remove Background",
                            description = "Isolate people and cut backgrounds on-device with on-point segmentation.",
                            icon = Icons.Default.FlipToBack,
                            accentColor = AccentCyan,
                            usagesLeft = if (isPremium) "Unlimited" else "$usesRemoverLeft left",
                            onClick = onNavigateToRemover
                        )
                    }
                }
            }

            if (showEnhancer) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        PremiumToolCard(
                            title = "Photo Enhancer",
                            description = "Upscale quality, sharpen blurry details, and equalize dynamic lighting.",
                            icon = Icons.Default.LensBlur,
                            accentColor = AccentPurple,
                            usagesLeft = if (isPremium) "Unlimited" else "$usesEnhancerLeft left",
                            onClick = onNavigateToEnhancer
                        )
                    }
                }
            }

            if (showGenerator) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        PremiumToolCard(
                            title = "Create & Edit Images",
                            description = "Generate brand-new visuals or restyle photos via Firebase AI Logic.",
                            icon = Icons.Default.Palette,
                            accentColor = AccentPink,
                            usagesLeft = if (isPremium) "Unlimited" else "$usesGeneratorLeft left",
                            onClick = onNavigateToGenerator
                        )
                    }
                }
            }

            if (showTranscribe) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        PremiumToolCard(
                            title = "Voice Transcriber",
                            description = "Record speech and convert audio into transcripts or AI image prompts.",
                            icon = Icons.Default.Mic,
                            accentColor = AccentTeal,
                            usagesLeft = "Live Mic",
                            onClick = onNavigateToTranscribe,
                            modifier = Modifier.testTag("home_transcribe_card")
                        )
                    }
                }
            }

            if (show3DStudio) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        PremiumToolCard(
                            title = "3D Scene Studio",
                            description = "Explore interactive WebGL PBR scenes, swap studio lighting & restyle renders.",
                            icon = Icons.Default.ViewInAr,
                            accentColor = AccentIndigo,
                            usagesLeft = "WebGL 3D",
                            onClick = onNavigateTo3DStudio,
                            modifier = Modifier.testTag("home_studio3d_card")
                        )
                    }
                }
            }

            // Bottom creations strip
            item {
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .background(DarkSurface, RoundedCornerShape(24.dp))
                        .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(24.dp))
                        .padding(vertical = 18.dp, horizontal = 18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "My Recent Creations",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Offline Room • $offlineProjectCount project(s)",
                                color = SemanticSuccess,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Text(
                            text = "History & All",
                            color = AccentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { onNavigateToGallery() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("home_view_all_creations")
                        )
                    }

                    if (creations.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp)
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Photo,
                                    contentDescription = null,
                                    tint = Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Your processed images will appear here.",
                                    color = Color.Gray,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                state = rowScrollState,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(creations) { creation ->
                                    val imageFile = File(creation.filePath)
                                    if (imageFile.exists()) {
                                        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
                                        if (bitmap != null) {
                                            Box {
                                                Image(
                                                    bitmap = bitmap.asImageBitmap(),
                                                    contentDescription = "Saved Creation",
                                                    modifier = Modifier
                                                        .size(76.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .border(
                                                            1.dp,
                                                            Color(0xFF475569),
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        .clickable {
                                                            selectedCreationForDialog = creation
                                                        },
                                                    contentScale = ContentScale.Crop
                                                )
                                                // Badge indicating tool format
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .background(
                                                            when (creation.toolType) {
                                                                "remover" -> Color(0xFF00E5FF)
                                                                "enhancer" -> Color(0xFF818CF8)
                                                                "studio3d" -> AccentIndigo
                                                                else -> Color(0xFFEC4899)
                                                            },
                                                            RoundedCornerShape(
                                                                topStart = 4.dp,
                                                                bottomEnd = 8.dp
                                                            )
                                                        )
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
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

                            // Custom Scroll Position indicator track under creations
                            Spacer(modifier = Modifier.height(10.dp))
                            RowScrollIndicator(
                                state = rowScrollState,
                                totalItems = creations.size,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }
        }
    }

    // Detail Popups Dialog for showing, sharing, and deleting items
    if (selectedCreationForDialog != null) {
        val creation = selectedCreationForDialog!!
        val f = File(creation.filePath)
        
        AlertDialog(
            onDismissRequest = { selectedCreationForDialog = null },
            title = {
                Text(
                    text = when (creation.toolType) {
                        "remover" -> "Background Cutout"
                        "enhancer" -> "Enhanced Photo"
                        else -> "Generated Artwork"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (f.exists()) {
                        val bitmap = BitmapFactory.decodeFile(f.absolutePath)
                        if (bitmap != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0F172A)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (creation.toolType == "remover") {
                                    CheckerboardPattern(modifier = Modifier.fillMaxSize())
                                }
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Details Preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                    if (creation.prompt.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Prompt: \"${creation.prompt}\"",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Saved on ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(creation.timestamp))}",
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        FileManager.shareImage(context, f)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share", color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCreationFromStore(creation)
                        selectedCreationForDialog = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                ) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete")
                }
            },
            containerColor = Color(0xFF1E293B),
            textContentColor = Color.White
        )
    }
}

@Composable
fun ToolItemCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    usagesLeft: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(accentColor.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Box(
                        modifier = Modifier
                            .background(accentColor.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = usagesLeft,
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    color = Color.LightGray,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
fun RowScrollIndicator(
    state: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier
) {
    val layoutInfo = state.layoutInfo
    val visibleItemsInfo = layoutInfo.visibleItemsInfo

    if (visibleItemsInfo.isEmpty() || totalItems <= 0) return

    val totalAvailable = layoutInfo.totalItemsCount
    val firstVisibleIndex = state.firstVisibleItemIndex

    val offsetFraction = if (totalAvailable > 0) {
        val firstVisibleItem = visibleItemsInfo.first()
        val firstOffset = -firstVisibleItem.offset.toFloat()
        val firstSize = firstVisibleItem.size.toFloat()
        if (firstSize > 0f) firstOffset / firstSize else 0f
    } else {
        0f
    }

    val currentScrollValue = firstVisibleIndex + offsetFraction
    val maxScrollOffset = (totalAvailable - visibleItemsInfo.size).coerceAtLeast(1).toFloat()
    val progress = (currentScrollValue / maxScrollOffset).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .width(60.dp)
            .height(4.dp)
            .background(Color(0xFF334155), RoundedCornerShape(2.dp))
    ) {
        val indicatorPercent = (visibleItemsInfo.size.toFloat() / totalAvailable.toFloat()).coerceIn(0.1f, 1f)
        val indicatorWidth = 60.dp * indicatorPercent
        val maxTravel = 60.dp - indicatorWidth
        val travelTranslation = maxTravel * progress

        Box(
            modifier = Modifier
                .offset(x = travelTranslation)
                .width(indicatorWidth)
                .fillMaxHeight()
                .background(AccentCyan, RoundedCornerShape(2.dp))
        )
    }
}

