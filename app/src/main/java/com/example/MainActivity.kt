package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LensBlur
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.backend.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.AuthTabMode
import com.example.ui.auth.GoogleCredentialHelper
import com.example.ui.components.InterstitialAdOverlay
import com.example.ui.components.RewardedAdVideoPlayer
import com.example.ui.screens.EnhancerScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.GeneratorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.RemoverScreen
import com.example.ui.screens.ThreeDStudioScreen
import com.example.ui.screens.TranscribeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check before any UI, ViewModel, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: StudioViewModel = viewModel(
                    factory = remember(applicationContext) {
                        StudioViewModel.factory(applicationContext)
                    }
                )

                val credentialManager = remember(this) { CredentialManager.create(this) }
                val coroutineScope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    GoogleCredentialHelper.attemptAutoSignIn(
                        context = this@MainActivity,
                        credentialManager = credentialManager,
                        scope = coroutineScope,
                        alreadySignedIn = viewModel.currentUser.value != null,
                        onIdTokenReady = { idToken ->
                            viewModel.signInWithGoogleIdToken(idToken)
                        },
                        onUnauthenticated = {}
                    )
                }

                var currentScreen by remember { mutableStateOf("home") }
                var authFromUpgrade by remember { mutableStateOf(false) }
                var authInitialTab by remember { mutableStateOf(AuthTabMode.LOGIN) }

                val showInterstitialAd by viewModel.showInterstitial.collectAsState()
                val isWatchingRewardedAd by viewModel.isWatchingRewarded.collectAsState()
                val rewardedSecondsLeft by viewModel.rewardedSecondsLeft.collectAsState()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        if (currentScreen in listOf("home", "remover", "enhancer", "generator", "gallery")) {
                            NavigationBar(
                                containerColor = Color(0xFF1E1E1E),
                                tonalElevation = 8.dp,
                                modifier = Modifier.border(
                                    width = 1.dp,
                                    color = Color(0xFF334155).copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                                )
                            ) {
                                val items = listOf(
                                    Triple("home", "Home", Pair(Icons.Filled.Home, Icons.Outlined.Home)),
                                    Triple("remover", "Remover", Pair(Icons.Filled.FlipToBack, Icons.Outlined.FlipToBack)),
                                    Triple("enhancer", "Enhancer", Pair(Icons.Filled.LensBlur, Icons.Outlined.LensBlur)),
                                    Triple("generator", "Generator", Pair(Icons.Filled.Palette, Icons.Outlined.Palette)),
                                    Triple("gallery", "Gallery", Pair(Icons.Filled.Collections, Icons.Outlined.Collections))
                                )
                                items.forEach { (route, label, iconsPair) ->
                                    val selected = currentScreen == route
                                    val activeColor = when (route) {
                                        "home" -> Color(0xFF6366F1)
                                        "remover" -> Color(0xFF00E5FF)
                                        "enhancer" -> Color(0xFF818CF8)
                                        "generator" -> Color(0xFFEC4899)
                                        "gallery" -> Color(0xFF8B5CF6)
                                        else -> Color.White
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentScreen = route },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) iconsPair.first else iconsPair.second,
                                                contentDescription = label,
                                                tint = if (selected) activeColor else Color.Gray
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                color = if (selected) activeColor else Color.Gray,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 11.sp
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            indicatorColor = activeColor.copy(alpha = 0.15f)
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Crossfade(targetState = currentScreen, label = "ScreenTransition") { screen ->
                            when (screen) {
                                "home" -> HomeScreen(
                                    viewModel = viewModel,
                                    onNavigateToRemover = { currentScreen = "remover" },
                                    onNavigateToEnhancer = { currentScreen = "enhancer" },
                                    onNavigateToGenerator = { currentScreen = "generator" },
                                    onNavigateToTranscribe = { currentScreen = "transcribe" },
                                    onNavigateTo3DStudio = { currentScreen = "studio3d" },
                                    onNavigateToPremium = { currentScreen = "premium" },
                                    onNavigateToGallery = { currentScreen = "gallery" },
                                    onNavigateToAuth = {
                                        authFromUpgrade = false
                                        authInitialTab = AuthTabMode.LOGIN
                                        currentScreen = "auth"
                                    }
                                )

                                "remover" -> {
                                    BackHandler { currentScreen = "home" }
                                    RemoverScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onNavigateToPremium = { currentScreen = "premium" }
                                    )
                                }

                                "enhancer" -> {
                                    BackHandler { currentScreen = "home" }
                                    EnhancerScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onNavigateToPremium = { currentScreen = "premium" }
                                    )
                                }

                                "generator" -> {
                                    BackHandler { currentScreen = "home" }
                                    GeneratorScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onNavigateToPremium = { currentScreen = "premium" },
                                        onNavigateToTranscribe = { currentScreen = "transcribe" }
                                    )
                                }

                                "transcribe" -> {
                                    BackHandler { currentScreen = "home" }
                                    TranscribeScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onSendPromptToImageStudio = {
                                            currentScreen = "generator"
                                        }
                                    )
                                }

                                "studio3d" -> {
                                    BackHandler { currentScreen = "home" }
                                    ThreeDStudioScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onSendRenderToImageStudio = {
                                            currentScreen = "generator"
                                        }
                                    )
                                }

                                "gallery" -> {
                                    BackHandler { currentScreen = "home" }
                                    GalleryScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onNavigateToRemover = { currentScreen = "remover" },
                                        onNavigateToEnhancer = { currentScreen = "enhancer" },
                                        onNavigateToGenerator = { currentScreen = "generator" }
                                    )
                                }

                                "premium" -> {
                                    BackHandler { currentScreen = "home" }
                                    PremiumScreen(
                                        viewModel = viewModel,
                                        onNavigateBack = { currentScreen = "home" },
                                        onNavigateToAuthForUpgrade = { isRegister ->
                                            authFromUpgrade = true
                                            authInitialTab = if (isRegister) AuthTabMode.REGISTER else AuthTabMode.LOGIN
                                            currentScreen = "auth"
                                        }
                                    )
                                }

                                "auth" -> {
                                    BackHandler {
                                        currentScreen = if (authFromUpgrade) "premium" else "home"
                                    }
                                    AuthScreen(
                                        viewModel = viewModel,
                                        requiredForUpgrade = authFromUpgrade,
                                        initialTab = authInitialTab,
                                        onAuthCompleted = {
                                            currentScreen = if (authFromUpgrade) "premium" else "home"
                                        },
                                        onNavigateBack = {
                                            currentScreen = if (authFromUpgrade) "premium" else "home"
                                        }
                                    )
                                }
                            }
                        }

                        InterstitialAdOverlay(
                            show = showInterstitialAd,
                            onDismiss = { viewModel.dismissInterstitialAd() }
                        )

                        RewardedAdVideoPlayer(
                            show = isWatchingRewardedAd,
                            secondsLeft = rewardedSecondsLeft,
                            onClose = {}
                        )
                    }
                }
            }
        }
    }
}
