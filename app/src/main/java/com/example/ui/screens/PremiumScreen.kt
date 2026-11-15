package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backend.firebase.UpgradeTransaction
import com.example.ui.auth.GoogleCredentialHelper
import com.example.ui.components.GradientButton
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.BorderColor
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.GradientPinkEnd
import com.example.ui.theme.GradientPurpleEnd
import com.example.ui.theme.GradientPurpleStart
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.UserAccountUiState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToAuthForUpgrade: (isRegisterPreferred: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isPremium by viewModel.isPremium.collectAsState()
    val extraUses by viewModel.extraUsesToday.collectAsState()
    val accountState by viewModel.userAccountState.collectAsStateWithLifecycle()
    val upgradesHistory by viewModel.upgradesHistory.collectAsStateWithLifecycle()

    val removerCount by viewModel.removerUsageCount.collectAsState()
    val enhancerCount by viewModel.enhancerUsageCount.collectAsState()
    val generatorCount by viewModel.generatorUsageCount.collectAsState()

    var billingProcessing by remember { mutableStateOf(false) }
    var upgradeError by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Pro Studio & Limits",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Firebase Studio Account Card (Login & Register gate status)
            AccountStatusCard(
                accountState = accountState,
                onOpenLogin = { onNavigateToAuthForUpgrade(false) },
                onOpenRegister = { onNavigateToAuthForUpgrade(true) },
                onSignOut = {
                    GoogleCredentialHelper.signOutWithCredentialCleanup(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBackendSignOut = { viewModel.signOutUser() },
                        onComplete = {
                            Toast.makeText(context, "Signed out of Studio account", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (isPremium && accountState is UserAccountUiState.Registered) {
                // Premium success presentation
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.verticalGradient(
                                    listOf(CardSurface, DeepCharcoal)
                                )
                            )
                            .border(1.2.dp, Color(0xFFFFB300), RoundedCornerShape(24.dp))
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "YOU ARE IN PRO STUDIO",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFB300),
                                letterSpacing = 1.sp
                            )
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Unlimited AI actions unlocked & synced to Firebase Cloud Firestore. Sponsor ad blocks disabled.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }
                }

                if (upgradesHistory.isNotEmpty()) {
                    UpgradeReceiptsCard(upgrades = upgradesHistory)
                    Spacer(modifier = Modifier.height(18.dp))
                }
            } else {
                // Benefits premium card pitch
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                        .border(
                            width = 1.2.dp,
                            brush = Brush.linearGradient(
                                listOf(GradientPurpleStart, GradientPinkEnd)
                            ),
                            shape = RoundedCornerShape(24.dp)
                        ),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface)
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.verticalGradient(
                                    listOf(CardSurface, DeepCharcoal.copy(alpha = 0.8f))
                                )
                            )
                            .padding(22.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(AccentPink.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = AccentPink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Upgrade to Pro Studio",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))

                        PremiumBenefitRow(
                            icon = Icons.Default.AllInclusive,
                            title = "Unlimited usage",
                            desc = "Say goodbye to daily limits on remover, enhancer and generators."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        PremiumBenefitRow(
                            icon = Icons.Default.Block,
                            title = "Remove Sponsor Ads",
                            desc = "Instant removal of home banners & skip intermediate interstitial breaks."
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        PremiumBenefitRow(
                            icon = Icons.Default.Hd,
                            title = "HD Upscaling & Cloud Sync",
                            desc = "Activate deep neural sharpening models and save your Pro license in Firebase."
                        )

                        if (upgradeError != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SemanticError.copy(alpha = 0.14f))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = SemanticError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = upgradeError!!, color = Color.White, fontSize = 12.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        when {
                            billingProcessing -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = AccentCyan,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "Saving upgrade to Firebase...",
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            accountState is UserAccountUiState.Registered -> {
                                GradientButton(
                                    text = "Upgrade to Pro Studio — $9.99",
                                    leadingIcon = Icons.Default.WorkspacePremium,
                                    onClick = {
                                        billingProcessing = true
                                        upgradeError = null
                                        scope.launch {
                                            val res = viewModel.upgradeCurrentUserToPro()
                                            billingProcessing = false
                                            res.onSuccess {
                                                Toast.makeText(
                                                    context,
                                                    "Pro Studio activated & stored in Firebase!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }.onFailure { err ->
                                                upgradeError = err.localizedMessage
                                                    ?: "Could not complete Firebase upgrade."
                                            }
                                        }
                                    },
                                    gradient = Brush.horizontalGradient(
                                        listOf(GradientPurpleStart, GradientPurpleEnd)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("premium_upgrade_confirm_button")
                                )
                            }

                            accountState is UserAccountUiState.NeedsRegistration -> {
                                GradientButton(
                                    text = "Complete Registration to Upgrade",
                                    leadingIcon = Icons.Default.PersonAdd,
                                    onClick = { onNavigateToAuthForUpgrade(true) },
                                    gradient = Brush.horizontalGradient(
                                        listOf(GradientPurpleStart, GradientPinkEnd)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("premium_upgrade_gate_button")
                                )
                            }

                            else -> {
                                GradientButton(
                                    text = "Login & Register to Upgrade",
                                    leadingIcon = Icons.Default.Lock,
                                    onClick = { onNavigateToAuthForUpgrade(true) },
                                    gradient = Brush.horizontalGradient(
                                        listOf(GradientPurpleStart, GradientPinkEnd)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("premium_upgrade_gate_button")
                                )
                            }
                        }
                    }
                }
            }

            // Usage limits stats cards
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(width = 1.dp, color = BorderColor, shape = RoundedCornerShape(24.dp)),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Daily Free Limit Balances",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    LimitTrackRow(
                        title = "Background Remover",
                        count = removerCount,
                        max = 5,
                        color = Color(0xFF00E5FF)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LimitTrackRow(
                        title = "Photo Enhancer",
                        count = enhancerCount,
                        max = 3,
                        color = Color(0xFF818CF8)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LimitTrackRow(
                        title = "AI Image Generator",
                        count = generatorCount,
                        max = 3,
                        color = Color(0xFFEC4899)
                    )

                    if (extraUses > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF020617))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PlayCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF00C853)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "+$extraUses ad rewards available today!",
                                    color = Color(0xFF00C853),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else if (!isPremium) {
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = {
                                viewModel.startRewardedAd {
                                    Toast.makeText(context, "Earned +3 free actions!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00C853)),
                            border = BorderStroke(1.dp, Color(0xFF00C853)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.PlayCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Watch ad for +3 plays today", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            TextButton(
                onClick = {
                    viewModel.resetPremiumStats()
                    Toast.makeText(context, "App limits reset to trial defaults!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = Color.Red),
                modifier = Modifier
                    .padding(bottom = 12.dp)
                    .testTag("premium_reset_limits_button")
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset All Premium Limits", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AccountStatusCard(
    accountState: UserAccountUiState,
    onOpenLogin: () -> Unit,
    onOpenRegister: () -> Unit,
    onSignOut: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderColor, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (accountState) {
                is UserAccountUiState.Registered -> {
                    val profile = accountState.profile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(AccentPurple.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            val subtitle = buildString {
                                if (profile.studioHandle.isNotBlank()) {
                                    append(profile.studioHandle)
                                    append(" • ")
                                }
                                append(profile.email)
                            }
                            Text(
                                text = subtitle,
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("premium_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign Out",
                                tint = TextSecondary
                            )
                        }
                    }
                }

                is UserAccountUiState.NeedsRegistration -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Signed In — Finish Registration",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = accountState.authUser.email,
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenRegister,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("premium_complete_registration_button"),
                        border = BorderStroke(1.dp, AccentCyan),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan)
                    ) {
                        Text("Complete Profile in Firebase", fontWeight = FontWeight.Bold)
                    }
                }

                is UserAccountUiState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = AccentCyan,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Syncing Firebase account...", color = TextSecondary, fontSize = 13.sp)
                    }
                }

                is UserAccountUiState.Error -> {
                    Text(
                        text = accountState.message,
                        color = SemanticError,
                        fontSize = 12.sp
                    )
                }

                is UserAccountUiState.Unauthenticated -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = AccentPink,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Account Required to Upgrade",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Login or register to store your Studio plan in Firebase.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenLogin,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("premium_open_login_button"),
                            border = BorderStroke(1.dp, AccentCyan),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan)
                        ) {
                            Text("Login", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenRegister,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("premium_open_register_button"),
                            border = BorderStroke(1.dp, AccentPink),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentPink)
                        ) {
                            Text("Register", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeReceiptsCard(upgrades: List<UpgradeTransaction>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderColor, RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = null,
                    tint = SemanticSuccess,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Firebase Upgrade Receipts",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            upgrades.take(3).forEach { tx ->
                val dateLabel = tx.createdAt?.toDate()?.let {
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it)
                } ?: DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = SemanticSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Pro Studio (${tx.status})",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = dateLabel,
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Text(
                        text = "$${String.format("%.2f", tx.amountUsd)}",
                        color = AccentCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun PremiumBenefitRow(
    icon: ImageVector,
    title: String,
    desc: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(0xFF00E5FF),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = desc,
                color = Color.LightGray,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
fun LimitTrackRow(
    title: String,
    count: Int,
    max: Int,
    color: Color
) {
    val remaining = (max - count).coerceIn(0, max)
    val progress = (count.toFloat() / max).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "$remaining/$max left",
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = Color(0xFF334155),
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}
