package com.example.backend.auth

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthenticatedUser(
    val uid: String,
    val email: String,
    val displayName: String
)

private fun FirebaseUser.toAuthenticatedUser(): AuthenticatedUser = AuthenticatedUser(
    uid = uid,
    email = email.orEmpty(),
    displayName = displayName.orEmpty()
)

class AuthBackendService(
    private val auth: FirebaseAuth = Firebase.auth
) {
    val currentUser: AuthenticatedUser?
        get() = auth.currentUser?.toAuthenticatedUser()

    fun authStateFlow(): Flow<AuthenticatedUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.toAuthenticatedUser())
        }
        trySend(auth.currentUser?.toAuthenticatedUser())
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithGoogleIdToken(idToken: String): Result<AuthenticatedUser> {
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(credential).await()
            val user = result.user?.toAuthenticatedUser()
                ?: return Result.failure(IllegalStateException("Google authentication succeeded without a Firebase user."))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut() {
        auth.signOut()
    }
}
