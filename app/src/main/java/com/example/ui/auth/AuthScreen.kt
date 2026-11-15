package com.example.ui.auth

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

enum class AuthTabMode {
    LOGIN,
    REGISTER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: StudioViewModel,
    requiredForUpgrade: Boolean,
    initialTab: AuthTabMode = AuthTabMode.LOGIN,
    onAuthCompleted: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val accountState by viewModel.userAccountState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(initialTab) }
    var displayName by remember { mutableStateOf("") }
    var studioHandle by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (selectedTab == AuthTabMode.LOGIN) "Studio Login" else "Create Studio Account",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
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
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(DeepCharcoal)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Emblem
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(GradientPurpleStart, GradientPinkEnd))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "AI Photo Studio Account",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Sign in or register with Google to sync your Studio profile and Pro Studio upgrade in Firebase.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                if (requiredForUpgrade) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AccentCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = AccentCyan.copy(alpha = 0.1f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Login and registration are required before upgrading to Pro Studio so your license is saved to Firebase.",
                                color = Color.White,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // If signed in with Google, check if registration is still pending or already complete
                when (val state = accountState) {
                    is UserAccountUiState.Registered -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SemanticSuccess.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SemanticSuccess,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Signed in as ${state.profile.displayName}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = state.profile.email,
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                GradientButton(
                                    text = if (requiredForUpgrade) "Continue to Pro Upgrade" else "Back to Studio",
                                    onClick = onAuthCompleted,
                                    gradient = Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_continue_button")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        GoogleCredentialHelper.signOutWithCredentialCleanup(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBackendSignOut = { viewModel.signOutUser() },
                                            onComplete = {
                                                Toast.makeText(context, "Signed out", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("auth_sign_out_button"),
                                    border = BorderStroke(1.dp, BorderColor),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                                ) {
                                    Text("Switch Google Account")
                                }
                            }
                        }
                    }

                    is UserAccountUiState.NeedsRegistration -> {
                        // Signed in with Google, now collect & store profile in Cloud Firestore
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AccentPurple.copy(alpha = 0.5f), RoundedCornerShape(22.dp)),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface)
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Complete Studio Registration",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Google account verified (${state.authUser.email}). Enter your Studio profile details to save your registration in Firebase.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                val initialName = remember(state.authUser.uid) {
                                    displayName.ifBlank { state.authUser.displayName }
                                }
                                if (displayName.isEmpty() && initialName.isNotEmpty()) {
                                    displayName = initialName
                                }

                                ProfileInputFields(
                                    displayName = displayName,
                                    onDisplayNameChange = {
                                        displayName = it
                                        errorMessage = null
                                    },
                                    studioHandle = studioHandle,
                                    onStudioHandleChange = {
                                        studioHandle = it
                                        errorMessage = null
                                    }
                                )

                                if (errorMessage != null) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    ErrorBanner(errorMessage!!)
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                if (isLoading) {
                                    LoadingRow("Saving Studio registration to Firebase...")
                                } else {
                                    GradientButton(
                                        text = "Save Profile & Complete Registration",
                                        leadingIcon = Icons.Default.PersonAdd,
                                        onClick = {
                                            if (displayName.trim().length < 2) {
                                                errorMessage = "Please enter a Studio Display Name (at least 2 characters)."
                                                return@GradientButton
                                            }
                                            isLoading = true
                                            errorMessage = null
                                            scope.launch {
                                                val result = viewModel.completeRegistrationForCurrentUser(
                                                    displayName = displayName,
                                                    studioHandle = studioHandle
                                                )
                                                isLoading = false
                                                result.onSuccess {
                                                    Toast.makeText(
                                                        context,
                                                        "Registered & synced with Firebase!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    onAuthCompleted()
                                                }.onFailure { err ->
                                                    errorMessage = err.localizedMessage
                                                        ?: "Failed to save registration in Firebase."
                                                }
                                            }
                                        },
                                        gradient = Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPinkEnd)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("auth_complete_registration_button")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        GoogleCredentialHelper.signOutWithCredentialCleanup(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBackendSignOut = { viewModel.signOutUser() }
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    border = BorderStroke(1.dp, BorderColor),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                                ) {
                                    Text("Use a Different Google Account")
                                }
                            }
                        }
                    }

                    else -> {
                        // Unauthenticated (or Loading): Login / Register Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1A1F2E), RoundedCornerShape(16.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AuthModeTabButton(
                                label = "Login",
                                icon = Icons.AutoMirrored.Filled.Login,
                                selected = selectedTab == AuthTabMode.LOGIN,
                                activeColor = AccentCyan,
                                onClick = {
                                    selectedTab = AuthTabMode.LOGIN
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_login")
                            )
                            AuthModeTabButton(
                                label = "Register",
                                icon = Icons.Default.PersonAdd,
                                selected = selectedTab == AuthTabMode.REGISTER,
                                activeColor = AccentPink,
                                onClick = {
                                    selectedTab = AuthTabMode.REGISTER
                                    errorMessage = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_register")
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderColor, RoundedCornerShape(22.dp)),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = CardSurface)
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                if (selectedTab == AuthTabMode.LOGIN) {
                                    Text(
                                        text = "Welcome Back",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Sign in with your Google account to load your Studio profile, Pro license, and upgrade receipts from Firebase.",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )

                                    if (errorMessage != null) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        ErrorBanner(errorMessage!!)
                                    }

                                    Spacer(modifier = Modifier.height(22.dp))

                                    if (isLoading) {
                                        LoadingRow("Signing in with Google & checking Firebase...")
                                    } else {
                                        GradientButton(
                                            text = "Sign in with Google",
                                            leadingIcon = Icons.Default.AccountCircle,
                                            onClick = {
                                                isLoading = true
                                                errorMessage = null
                                                GoogleCredentialHelper.launchInteractiveGoogleSignIn(
                                                    context = context,
                                                    credentialManager = credentialManager,
                                                    scope = scope,
                                                    onIdTokenReady = { idToken ->
                                                        val loginResult = viewModel.loginWithGoogleAndFetchProfile(idToken)
                                                        isLoading = false
                                                        loginResult.onSuccess { existingProfile ->
                                                            if (existingProfile != null) {
                                                                Toast.makeText(
                                                                    context,
                                                                    "Welcome back, ${existingProfile.displayName}!",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                                onAuthCompleted()
                                                            } else {
                                                                // Signed in with Google, userAccountState automatically
                                                                // switches to NeedsRegistration so they can finish registration.
                                                                Toast.makeText(
                                                                    context,
                                                                    "Google verified! Complete your registration below.",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }.onFailure { err ->
                                                            errorMessage = err.localizedMessage
                                                                ?: "Login failed. Please try again."
                                                        }
                                                    },
                                                    onAuthError = { msg ->
                                                        isLoading = false
                                                        errorMessage = msg
                                                    },
                                                    onAuthCancelled = {
                                                        isLoading = false
                                                    }
                                                )
                                            },
                                            gradient = Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPurpleEnd)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_login_google_button")
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Register Studio Account",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Choose your Studio display name and verify with Google to store your account in Firebase Firestore.",
                                        color = TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )

                                    Spacer(modifier = Modifier.height(16.dp))

                                    ProfileInputFields(
                                        displayName = displayName,
                                        onDisplayNameChange = {
                                            displayName = it
                                            errorMessage = null
                                        },
                                        studioHandle = studioHandle,
                                        onStudioHandleChange = {
                                            studioHandle = it
                                            errorMessage = null
                                        }
                                    )

                                    if (errorMessage != null) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ErrorBanner(errorMessage!!)
                                    }

                                    Spacer(modifier = Modifier.height(20.dp))

                                    if (isLoading) {
                                        LoadingRow("Creating Firebase Studio account...")
                                    } else {
                                        GradientButton(
                                            text = "Register with Google",
                                            leadingIcon = Icons.Default.PersonAdd,
                                            onClick = {
                                                if (displayName.trim().length < 2) {
                                                    errorMessage = "Please enter a Studio Display Name (at least 2 characters)."
                                                    return@GradientButton
                                                }
                                                isLoading = true
                                                errorMessage = null
                                                GoogleCredentialHelper.launchInteractiveGoogleSignIn(
                                                    context = context,
                                                    credentialManager = credentialManager,
                                                    scope = scope,
                                                    onIdTokenReady = { idToken ->
                                                        val regResult = viewModel.registerWithGoogleAndCreateProfile(
                                                            idToken = idToken,
                                                            displayName = displayName,
                                                            studioHandle = studioHandle
                                                        )
                                                        isLoading = false
                                                        regResult.onSuccess { created ->
                                                            Toast.makeText(
                                                                context,
                                                                "Account registered for ${created.displayName}!",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                            onAuthCompleted()
                                                        }.onFailure { err ->
                                                            errorMessage = err.localizedMessage
                                                                ?: "Registration failed. Please try again."
                                                        }
                                                    },
                                                    onAuthError = { msg ->
                                                        isLoading = false
                                                        errorMessage = msg
                                                    },
                                                    onAuthCancelled = {
                                                        isLoading = false
                                                    }
                                                )
                                            },
                                            gradient = Brush.horizontalGradient(listOf(GradientPurpleStart, GradientPinkEnd)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("auth_register_google_button")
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

@Composable
private fun AuthModeTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeColor.copy(alpha = 0.18f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, activeColor.copy(alpha = 0.6f)) else null,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeColor else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) Color.White else TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun ProfileInputFields(
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    studioHandle: String,
    onStudioHandleChange: (String) -> Unit
) {
    OutlinedTextField(
        value = displayName,
        onValueChange = onDisplayNameChange,
        label = { Text("Studio Display Name *") },
        placeholder = { Text("e.g. Alex Rivera") },
        leadingIcon = {
            Icon(imageVector = Icons.Default.Badge, contentDescription = null, tint = AccentCyan)
        },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AccentCyan,
            unfocusedBorderColor = BorderColor,
            focusedLabelColor = AccentCyan,
            unfocusedLabelColor = TextSecondary
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_register_name_input")
    )

    Spacer(modifier = Modifier.height(12.dp))

    OutlinedTextField(
        value = studioHandle,
        onValueChange = onStudioHandleChange,
        label = { Text("Studio Handle (Optional)") },
        placeholder = { Text("@studio_creator") },
        leadingIcon = {
            Icon(imageVector = Icons.Default.AlternateEmail, contentDescription = null, tint = AccentPurple)
        },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AccentPurple,
            unfocusedBorderColor = BorderColor,
            focusedLabelColor = AccentPurple,
            unfocusedLabelColor = TextSecondary
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_register_handle_input")
    )
}

@Composable
private fun ErrorBanner(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SemanticError.copy(alpha = 0.14f))
            .border(1.dp, SemanticError.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp)
            .testTag("auth_error_banner"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = SemanticError,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun LoadingRow(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = AccentCyan,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = AccentCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
