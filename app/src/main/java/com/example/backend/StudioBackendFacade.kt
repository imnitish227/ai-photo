package com.example.backend

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import com.example.backend.ai.FirebaseAiService
import com.example.backend.auth.AuthBackendService
import com.example.backend.auth.AuthenticatedUser
import com.example.backend.firebase.FirestoreUserRepository
import com.example.backend.firebase.UpgradeTransaction
import com.example.backend.firebase.UserAccountProfile
import com.example.data.db.AppDatabase
import com.example.data.db.Creation
import com.example.data.db.ProjectHistory
import com.example.data.repository.LocalProjectRepository
import kotlinx.coroutines.flow.Flow

/**
 * Unified backend facade separating persistence (Firebase Firestore, Firebase Auth, Local Room Repository, Prefs)
 * and AI/media networking (Firebase AI Logic, Photoroom) from the Jetpack Compose frontend and ViewModel.
 */
class StudioBackendFacade(
    private val appContext: Context,
    private val authService: AuthBackendService,
    private val userRepository: FirestoreUserRepository,
    private val localRepository: LocalProjectRepository,
    private val firebaseAiService: FirebaseAiService = FirebaseAiService()
) {
    private val prefs: SharedPreferences
        get() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- Authentication ---
    val currentUser: AuthenticatedUser?
        get() = authService.currentUser

    fun authStateFlow(): Flow<AuthenticatedUser?> = authService.authStateFlow()

    suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthenticatedUser> =
        authService.signInWithGoogleIdToken(idToken)

    fun signOut() {
        authService.signOut()
    }

    // --- Cloud Firestore Account & Upgrades ---
    fun observeUserProfile(userId: String): Flow<UserAccountProfile?> =
        userRepository.observeUserProfile(userId)

    fun observeUpgrades(userId: String): Flow<List<UpgradeTransaction>> =
        userRepository.observeUpgrades(userId)

    suspend fun getUserProfile(userId: String? = null): Result<UserAccountProfile?> =
        userRepository.getUserProfile(userId)

    suspend fun registerUserProfile(
        displayName: String,
        studioHandle: String = "",
        emailOverride: String? = null
    ): Result<UserAccountProfile> =
        userRepository.registerUserProfile(displayName, studioHandle, emailOverride)

    suspend fun upgradeToPro(
        billingProvider: String = "google_play_billing",
        amountUsd: Double = 9.99
    ): Result<UpgradeTransaction> {
        val result = userRepository.upgradeToPro(billingProvider, amountUsd)
        if (result.isSuccess) {
            setLocalPremiumCache(true)
        }
        return result
    }

    suspend fun resetAccountPlanToFree(): Result<Unit> {
        setLocalPremiumCache(false)
        setExtraUsesToday(0)
        resetDailyUsages()
        return if (authService.currentUser != null) {
            userRepository.downgradeToFree()
        } else {
            Result.success(Unit)
        }
    }

    // --- Local Trial Usage & Preferences ---
    fun getLocalPremiumCache(): Boolean = prefs.getBoolean(KEY_IS_PREMIUM, false)

    fun setLocalPremiumCache(isPremium: Boolean) {
        prefs.edit().putBoolean(KEY_IS_PREMIUM, isPremium).apply()
    }

    fun getExtraUsesToday(): Int = prefs.getInt(KEY_EXTRA_USES, 0)

    fun setExtraUsesToday(uses: Int) {
        prefs.edit().putInt(KEY_EXTRA_USES, uses.coerceAtLeast(0)).apply()
    }

    suspend fun refreshDailyUsages(): Map<String, Int> =
        localRepository.refreshDailyUsages(TOOL_TYPES)

    suspend fun recordToolUsage(tool: String, newCount: Int) =
        localRepository.recordToolUsage(tool, newCount)

    suspend fun resetDailyUsages() =
        localRepository.resetDailyUsages(TOOL_TYPES)

    // --- Offline Room Creations & Project History (via LocalProjectRepository) ---
    fun observeCreations(): Flow<List<Creation>> = localRepository.allCreations

    fun observeProjectHistory(): Flow<List<ProjectHistory>> = localRepository.allProjects

    fun observeProjectCount(): Flow<Int> = localRepository.projectCount

    fun observeTotalOfflineBytes(): Flow<Long> = localRepository.totalOfflineBytes

    fun searchProjectHistory(query: String): Flow<List<ProjectHistory>> =
        localRepository.searchProjects(query)

    suspend fun getAllCreations(): List<Creation> = localRepository.getAllCreationsSnapshot()

    suspend fun saveCreation(
        bitmap: Bitmap,
        tool: String,
        prompt: String = "",
        title: String = "",
        engineName: String = "",
        parametersSummary: String = "",
        sourceBitmap: Bitmap? = null
    ): List<Creation> = localRepository.saveProcessedPhotoProject(
        bitmap = bitmap,
        toolType = tool,
        prompt = prompt,
        title = title,
        engineName = engineName,
        parametersSummary = parametersSummary,
        sourceBitmap = sourceBitmap
    )

    suspend fun saveNoteProject(
        title: String,
        tool: String,
        engineName: String,
        parametersSummary: String,
        promptOrNotes: String
    ): Long = localRepository.saveNoteProject(
        title = title,
        toolType = tool,
        engineName = engineName,
        parametersSummary = parametersSummary,
        promptOrNotes = promptOrNotes
    )

    suspend fun toggleProjectPinned(project: ProjectHistory) =
        localRepository.toggleProjectPinned(project)

    suspend fun updateProjectDetails(projectId: Long, title: String, notes: String) =
        localRepository.updateProjectDetails(projectId, title, notes)

    suspend fun deleteCreation(creation: Creation): List<Creation> =
        localRepository.deleteCreation(creation)

    suspend fun deleteProject(project: ProjectHistory) =
        localRepository.deleteProject(project)

    // --- Firebase AI Logic: Image Generation, Image Editing & Audio Transcription ---
    suspend fun generateArtwork(prompt: String, style: String, aspectRatio: String): Bitmap =
        firebaseAiService.generateImage(prompt = prompt, style = style, aspectRatio = aspectRatio)

    suspend fun editArtwork(inputBitmap: Bitmap, editInstruction: String, aspectRatio: String): Bitmap =
        firebaseAiService.editImage(
            inputBitmap = inputBitmap,
            editInstruction = editInstruction,
            aspectRatio = aspectRatio
        )

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        modeHint: String = "Clean verbatim transcript with proper punctuation."
    ): String = firebaseAiService.transcribeAudio(
        audioBytes = audioBytes,
        mimeType = mimeType,
        modeHint = modeHint
    )

    companion object {
        private const val PREFS_NAME = "ai_studio_prefs"
        private const val KEY_IS_PREMIUM = "is_premium"
        private const val KEY_EXTRA_USES = "extra_uses"
        private val TOOL_TYPES = listOf("remover", "enhancer", "generator", "transcribe")

        fun create(context: Context): StudioBackendFacade {
            val appCtx = context.applicationContext
            val roomDb = AppDatabase.getDatabase(appCtx)
            val repository = LocalProjectRepository(
                appContext = appCtx,
                database = roomDb
            )
            return StudioBackendFacade(
                appContext = appCtx,
                authService = AuthBackendService(),
                userRepository = FirestoreUserRepository(appCtx),
                localRepository = repository,
                firebaseAiService = FirebaseAiService()
            )
        }
    }
}
