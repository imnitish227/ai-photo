package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.backend.StudioBackendFacade
import com.example.backend.auth.AuthenticatedUser
import com.example.backend.firebase.UpgradeTransaction
import com.example.backend.firebase.UserAccountProfile
import com.example.data.db.Creation
import com.example.data.db.ProjectHistory
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UserAccountUiState {
    data object Unauthenticated : UserAccountUiState
    data object Loading : UserAccountUiState
    data class NeedsRegistration(val authUser: AuthenticatedUser) : UserAccountUiState
    data class Registered(val profile: UserAccountProfile) : UserAccountUiState
    data class Error(val message: String) : UserAccountUiState
}

sealed interface AiImageUiState {
    data object Idle : AiImageUiState
    data object Loading : AiImageUiState
    data class Success(val bitmap: Bitmap) : AiImageUiState
    data class Error(val message: String) : AiImageUiState
}

sealed interface TranscribeUiState {
    data object Idle : TranscribeUiState
    data object Loading : TranscribeUiState
    data class Success(val transcript: String, val durationSeconds: Int) : TranscribeUiState
    data class Error(val message: String) : TranscribeUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val backend: StudioBackendFacade
) : ViewModel() {

    private val roomCollectionScope = CoroutineScope(viewModelScope.coroutineContext + Dispatchers.IO)

    val creations: StateFlow<List<Creation>> = backend.observeCreations()
        .stateIn(
            scope = roomCollectionScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val projectHistory: StateFlow<List<ProjectHistory>> = backend.observeProjectHistory()
        .stateIn(
            scope = roomCollectionScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val offlineProjectCount: StateFlow<Int> = backend.observeProjectCount()
        .stateIn(
            scope = roomCollectionScope,
            started = SharingStarted.Eagerly,
            initialValue = 0
        )

    val offlineStorageBytes: StateFlow<Long> = backend.observeTotalOfflineBytes()
        .stateIn(
            scope = roomCollectionScope,
            started = SharingStarted.Eagerly,
            initialValue = 0L
        )

    val currentUser: StateFlow<AuthenticatedUser?> = backend.authStateFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = backend.currentUser
        )

    // Auth-gated Firestore profile observation: zero Firestore queries run when currentUser == null.
    val userAccountState: StateFlow<UserAccountUiState> = currentUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(UserAccountUiState.Unauthenticated)
            } else {
                backend.observeUserProfile(user.uid)
                    .map<UserAccountProfile?, UserAccountUiState> { profile ->
                        if (profile != null) {
                            _isPremium.value = profile.isPremium
                            backend.setLocalPremiumCache(profile.isPremium)
                            UserAccountUiState.Registered(profile)
                        } else {
                            _isPremium.value = false
                            UserAccountUiState.NeedsRegistration(user)
                        }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        emit(UserAccountUiState.Error(rootError.localizedMessage ?: "Failed to load account profile"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = if (backend.currentUser == null) UserAccountUiState.Unauthenticated else UserAccountUiState.Loading
        )

    val upgradesHistory: StateFlow<List<UpgradeTransaction>> = currentUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(emptyList())
            } else {
                backend.observeUpgrades(user.uid)
                    .catch { emit(emptyList()) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    private val _removerUsageCount = MutableStateFlow(0)
    val removerUsageCount: StateFlow<Int> = _removerUsageCount.asStateFlow()

    private val _enhancerUsageCount = MutableStateFlow(0)
    val enhancerUsageCount: StateFlow<Int> = _enhancerUsageCount.asStateFlow()

    private val _generatorUsageCount = MutableStateFlow(0)
    val generatorUsageCount: StateFlow<Int> = _generatorUsageCount.asStateFlow()

    private val _extraUsesToday = MutableStateFlow(0)
    val extraUsesToday: StateFlow<Int> = _extraUsesToday.asStateFlow()

    // Firebase AI Logic states
    private val _aiImageUiState = MutableStateFlow<AiImageUiState>(AiImageUiState.Idle)
    val aiImageUiState: StateFlow<AiImageUiState> = _aiImageUiState.asStateFlow()

    private val _transcribeUiState = MutableStateFlow<TranscribeUiState>(TranscribeUiState.Idle)
    val transcribeUiState: StateFlow<TranscribeUiState> = _transcribeUiState.asStateFlow()

    // Cross-tool handoffs (Voice Transcribe -> Image Studio; 3D Studio Render -> Image Edit)
    private val _pendingGeneratorPrompt = MutableStateFlow<String?>(null)
    val pendingGeneratorPrompt: StateFlow<String?> = _pendingGeneratorPrompt.asStateFlow()

    private val _pendingEditBitmap = MutableStateFlow<Bitmap?>(null)
    val pendingEditBitmap: StateFlow<Bitmap?> = _pendingEditBitmap.asStateFlow()

    // Ads state
    private val _showInterstitial = MutableStateFlow(false)
    val showInterstitial: StateFlow<Boolean> = _showInterstitial.asStateFlow()

    private val _isWatchingRewarded = MutableStateFlow(false)
    val isWatchingRewarded: StateFlow<Boolean> = _isWatchingRewarded.asStateFlow()

    private val _rewardedSecondsLeft = MutableStateFlow(5)
    val rewardedSecondsLeft: StateFlow<Int> = _rewardedSecondsLeft.asStateFlow()

    private var actionCount = 0
    private var onAdClosed: (() -> Unit)? = null

    init {
        loadInitialLocalState()
    }

    private fun loadInitialLocalState() {
        viewModelScope.launch(Dispatchers.IO) {
            _extraUsesToday.value = backend.getExtraUsesToday()
            // Do not read or enable Cloud Pro status when signed out; wait for Firebase auth state.
            if (backend.currentUser == null) {
                _isPremium.value = false
            }
            val counts = backend.refreshDailyUsages()
            _removerUsageCount.value = counts["remover"] ?: 0
            _enhancerUsageCount.value = counts["enhancer"] ?: 0
            _generatorUsageCount.value = counts["generator"] ?: 0
        }
    }

    // --- Authentication, Registration & Upgrade (Backend Delegated) ---

    suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthenticatedUser> {
        return backend.signInWithGoogleIdToken(idToken)
    }

    suspend fun loginWithGoogleAndFetchProfile(idToken: String): Result<UserAccountProfile?> {
        val authResult = backend.signInWithGoogleIdToken(idToken)
        if (authResult.isFailure) {
            return Result.failure(authResult.exceptionOrNull() ?: IllegalStateException("Google Sign-In failed"))
        }
        val uid = authResult.getOrThrow().uid
        val profileResult = backend.getUserProfile(uid)
        val profile = profileResult.getOrNull()
        if (profile != null) {
            _isPremium.value = profile.isPremium
            backend.setLocalPremiumCache(profile.isPremium)
        }
        return profileResult
    }

    suspend fun registerWithGoogleAndCreateProfile(
        idToken: String,
        displayName: String,
        studioHandle: String
    ): Result<UserAccountProfile> {
        val authResult = backend.signInWithGoogleIdToken(idToken)
        if (authResult.isFailure) {
            return Result.failure(authResult.exceptionOrNull() ?: IllegalStateException("Google Sign-In failed"))
        }
        val user = authResult.getOrThrow()
        val resolvedName = displayName.trim().ifBlank { user.displayName.ifBlank { "Studio Creator" } }
        val regResult = backend.registerUserProfile(
            displayName = resolvedName,
            studioHandle = studioHandle.trim(),
            emailOverride = user.email
        )
        regResult.onSuccess { profile ->
            _isPremium.value = profile.isPremium
            backend.setLocalPremiumCache(profile.isPremium)
        }
        return regResult
    }

    suspend fun completeRegistrationForCurrentUser(
        displayName: String,
        studioHandle: String
    ): Result<UserAccountProfile> {
        val user = backend.currentUser
            ?: return Result.failure(IllegalStateException("Please sign in with Google first."))
        val resolvedName = displayName.trim().ifBlank { user.displayName.ifBlank { "Studio Creator" } }
        val regResult = backend.registerUserProfile(
            displayName = resolvedName,
            studioHandle = studioHandle.trim(),
            emailOverride = user.email
        )
        regResult.onSuccess { profile ->
            _isPremium.value = profile.isPremium
            backend.setLocalPremiumCache(profile.isPremium)
        }
        return regResult
    }

    suspend fun upgradeCurrentUserToPro(
        billingProvider: String = "google_play_billing",
        amountUsd: Double = 9.99
    ): Result<UpgradeTransaction> {
        val result = backend.upgradeToPro(billingProvider = billingProvider, amountUsd = amountUsd)
        result.onSuccess {
            _isPremium.value = true
        }
        return result
    }

    fun signOutUser() {
        backend.signOut()
        _isPremium.value = false
        backend.setLocalPremiumCache(false)
    }

    // --- Usage Limits & Ads ---

    fun getUsageLimit(tool: String): Int {
        return when (tool) {
            "remover" -> 5
            "enhancer" -> 3
            "generator" -> 3
            else -> 3
        }
    }

    fun getUsageLeft(tool: String): Int {
        if (_isPremium.value) return 99999
        val usageMax = getUsageLimit(tool)
        val currentCount = when (tool) {
            "remover" -> _removerUsageCount.value
            "enhancer" -> _enhancerUsageCount.value
            "generator" -> _generatorUsageCount.value
            else -> 0
        }
        val left = (usageMax - currentCount).coerceIn(0, usageMax)
        return left + _extraUsesToday.value
    }

    fun checkAndConsumeLimit(tool: String): Boolean {
        if (_isPremium.value) return true

        val current = when (tool) {
            "remover" -> _removerUsageCount.value
            "enhancer" -> _enhancerUsageCount.value
            "generator" -> _generatorUsageCount.value
            else -> 0
        }
        val leftDirect = getUsageLimit(tool) - current

        if (leftDirect > 0) {
            val updatedCount = current + 1
            updateUsageFlow(tool, updatedCount)
            viewModelScope.launch {
                backend.recordToolUsage(tool, updatedCount)
            }
            return true
        } else if (_extraUsesToday.value > 0) {
            val updatedExtra = _extraUsesToday.value - 1
            _extraUsesToday.value = updatedExtra
            backend.setExtraUsesToday(updatedExtra)
            return true
        }

        return false
    }

    private fun updateUsageFlow(type: String, count: Int) {
        when (type) {
            "remover" -> _removerUsageCount.value = count
            "enhancer" -> _enhancerUsageCount.value = count
            "generator" -> _generatorUsageCount.value = count
        }
    }

    fun incrementActionAndShowInterstitial(onClosed: () -> Unit) {
        if (_isPremium.value) {
            onClosed()
            return
        }
        actionCount++
        if (actionCount >= 2) {
            actionCount = 0
            onAdClosed = onClosed
            _showInterstitial.value = true
        } else {
            onClosed()
        }
    }

    fun dismissInterstitialAd() {
        _showInterstitial.value = false
        onAdClosed?.invoke()
        onAdClosed = null
    }

    fun startRewardedAd(onRewarded: () -> Unit) {
        viewModelScope.launch {
            _rewardedSecondsLeft.value = 5
            _isWatchingRewarded.value = true
            while (_rewardedSecondsLeft.value > 0) {
                delay(1000)
                _rewardedSecondsLeft.value = _rewardedSecondsLeft.value - 1
            }
            _isWatchingRewarded.value = false

            val updatedExtra = _extraUsesToday.value + 3
            _extraUsesToday.value = updatedExtra
            backend.setExtraUsesToday(updatedExtra)

            onRewarded()
        }
    }

    fun watchRewardedAdForMoreUses() {
        startRewardedAd {}
    }

    fun resetPremiumStats() {
        _isPremium.value = false
        _extraUsesToday.value = 0
        _removerUsageCount.value = 0
        _enhancerUsageCount.value = 0
        _generatorUsageCount.value = 0
        viewModelScope.launch {
            backend.resetAccountPlanToFree()
        }
    }

    // --- Offline Creations Gallery & Project History (Room Flow + Repository) ---

    fun saveCreation(
        bitmap: Bitmap,
        tool: String,
        prompt: String = "",
        title: String = "",
        engineName: String = "",
        parametersSummary: String = "",
        sourceBitmap: Bitmap? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            backend.saveCreation(
                bitmap = bitmap,
                tool = tool,
                prompt = prompt,
                title = title,
                engineName = engineName,
                parametersSummary = parametersSummary,
                sourceBitmap = sourceBitmap
            )
        }
    }

    fun deleteCreationFromStore(creation: Creation) {
        viewModelScope.launch(Dispatchers.IO) {
            backend.deleteCreation(creation)
        }
    }

    fun toggleProjectPin(project: ProjectHistory) {
        viewModelScope.launch(Dispatchers.IO) {
            backend.toggleProjectPinned(project)
        }
    }

    fun updateProjectDetails(projectId: Long, title: String, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            backend.updateProjectDetails(projectId, title, notes)
        }
    }

    fun deleteProjectFromHistory(project: ProjectHistory) {
        viewModelScope.launch(Dispatchers.IO) {
            backend.deleteProject(project)
        }
    }

    /**
     * Loads an offline saved project back into AI Image Studio (bitmap or transcript prompt).
     */
    fun loadOfflineProjectForEditing(project: ProjectHistory): Boolean {
        val path = project.outputFilePath ?: project.sourceFilePath
        if (path != null) {
            val file = File(path)
            if (file.exists()) {
                val decoded = BitmapFactory.decodeFile(file.absolutePath)
                if (decoded != null) {
                    queueBitmapForImageEdit(decoded)
                    if (project.promptOrNotes.isNotBlank()) {
                        queuePromptForImageStudio(project.promptOrNotes)
                    }
                    return true
                }
            }
        }
        if (project.promptOrNotes.isNotBlank()) {
            queuePromptForImageStudio(project.promptOrNotes)
            return true
        }
        return false
    }

    // --- Image Generation & Editing (Firebase AI Logic - Delegated to Backend) ---

    suspend fun generateImageFromGemini(prompt: String, style: String, aspectRatio: String): Bitmap {
        return backend.generateArtwork(prompt, style, aspectRatio)
    }

    suspend fun editImageWithGemini(inputBitmap: Bitmap, editInstruction: String, aspectRatio: String): Bitmap {
        return backend.editArtwork(inputBitmap, editInstruction, aspectRatio)
    }

    fun generateArtworkStatefully(
        prompt: String,
        style: String,
        aspectRatio: String,
        onSuccess: (Bitmap) -> Unit = {}
    ) {
        viewModelScope.launch {
            _aiImageUiState.value = AiImageUiState.Loading
            try {
                val bitmap = backend.generateArtwork(prompt, style, aspectRatio)
                _aiImageUiState.value = AiImageUiState.Success(bitmap)
                onSuccess(bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiImageUiState.value = AiImageUiState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun editArtworkStatefully(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspectRatio: String,
        onSuccess: (Bitmap) -> Unit = {}
    ) {
        viewModelScope.launch {
            _aiImageUiState.value = AiImageUiState.Loading
            try {
                val bitmap = backend.editArtwork(inputBitmap, editInstruction, aspectRatio)
                _aiImageUiState.value = AiImageUiState.Success(bitmap)
                onSuccess(bitmap)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiImageUiState.value = AiImageUiState.Error(e.localizedMessage ?: "Image editing failed.")
            }
        }
    }

    fun resetAiImageUiState() {
        _aiImageUiState.value = AiImageUiState.Idle
    }

    // --- Audio Transcription (Firebase AI Logic - Delegated to Backend) ---

    fun transcribeAudioClip(
        audioBytes: ByteArray,
        durationSeconds: Int,
        modeHint: String
    ) {
        viewModelScope.launch {
            _transcribeUiState.value = TranscribeUiState.Loading
            try {
                val text = backend.transcribeAudio(
                    audioBytes = audioBytes,
                    mimeType = "audio/mp4",
                    modeHint = modeHint
                )
                backend.saveNoteProject(
                    title = text.trim().take(36).ifBlank { "Voice Transcript" },
                    tool = "transcribe",
                    engineName = "gemini-3.5-transcribe",
                    parametersSummary = "Duration: ${durationSeconds}s • $modeHint",
                    promptOrNotes = text
                )
                _transcribeUiState.value = TranscribeUiState.Success(text, durationSeconds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _transcribeUiState.value = TranscribeUiState.Error(
                    e.localizedMessage ?: "Audio transcription failed."
                )
            }
        }
    }

    fun resetTranscribeState() {
        _transcribeUiState.value = TranscribeUiState.Idle
    }

    // --- Cross-Tool Handoffs ---

    fun queuePromptForImageStudio(prompt: String) {
        _pendingGeneratorPrompt.value = prompt
    }

    fun consumePendingGeneratorPrompt(): String? {
        val current = _pendingGeneratorPrompt.value
        _pendingGeneratorPrompt.value = null
        return current
    }

    fun queueBitmapForImageEdit(bitmap: Bitmap) {
        _pendingEditBitmap.value = bitmap
    }

    fun consumePendingEditBitmap(): Bitmap? {
        val current = _pendingEditBitmap.value
        _pendingEditBitmap.value = null
        return current
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                StudioViewModel(StudioBackendFacade.create(context.applicationContext))
            }
        }
    }
}
