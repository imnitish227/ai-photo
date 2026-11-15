package com.example.backend.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    fun observeUserProfile(userId: String): Flow<UserAccountProfile?> {
        val docRef = db.collection("users").document(userId)
        return docRef.snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserAccountProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path, auth)
                }
                throw error
            }
    }

    fun observeUpgrades(userId: String): Flow<List<UpgradeTransaction>> {
        val colRef = db.collection("users").document(userId).collection("upgrades")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    UpgradeTransaction::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path, auth)
                }
                throw error
            }
    }

    suspend fun getUserProfile(userId: String? = null): Result<UserAccountProfile?> {
        val targetUid = try {
            userId ?: requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(targetUid)
        return try {
            val snapshot = docRef.get().await()
            val profile = if (snapshot.exists()) {
                snapshot.toObject(
                    UserAccountProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun registerUserProfile(
        displayName: String,
        studioHandle: String = "",
        emailOverride: String? = null
    ): Result<UserAccountProfile> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val sanitizedName = displayName.trim().let { raw ->
            when {
                raw.length < 2 -> auth.currentUser?.displayName?.trim()?.takeIf { it.length >= 2 } ?: "Studio Creator"
                raw.length > 60 -> raw.take(60)
                else -> raw
            }
        }
        val sanitizedHandle = studioHandle.trim().take(40)
        val resolvedEmail = (emailOverride?.trim()?.takeIf { it.length >= 3 }
            ?: auth.currentUser?.email?.trim()?.takeIf { it.length >= 3 }
            ?: "$uid@studio.local").take(120)

        val docRef = db.collection("users").document(uid)
        return try {
            val existingSnapshot = docRef.get().await()
            if (existingSnapshot.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to sanitizedName,
                        "studioHandle" to sanitizedHandle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", sanitizedName)
                    put("email", resolvedEmail)
                    if (sanitizedHandle.isNotEmpty()) {
                        put("studioHandle", sanitizedHandle)
                    }
                    put("plan", UserAccountProfile.PLAN_FREE)
                    put("isPremium", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }

            val updatedSnapshot = docRef.get().await()
            val savedProfile = updatedSnapshot.toObject(
                UserAccountProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserAccountProfile(
                id = uid,
                userId = uid,
                displayName = sanitizedName,
                email = resolvedEmail,
                studioHandle = sanitizedHandle,
                plan = UserAccountProfile.PLAN_FREE,
                isPremium = false
            )
            Result.success(savedProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun upgradeToPro(
        billingProvider: String = "google_play_billing",
        amountUsd: Double = 9.99
    ): Result<UpgradeTransaction> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val userRef = db.collection("users").document(uid)
        val upgradeId = "upg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val upgradeRef = userRef.collection("upgrades").document(upgradeId)

        return try {
            val existingUser = userRef.get().await()
            if (!existingUser.exists()) {
                return Result.failure(
                    IllegalStateException("Please register your Studio account before upgrading to Pro.")
                )
            }

            val cleanProvider = billingProvider.trim().ifBlank { "google_play_billing" }.take(40)
            val cleanAmount = amountUsd.coerceIn(0.0, 1000.0)

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "plan" to UserAccountProfile.PLAN_PRO_STUDIO,
                    "isPremium" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                upgradeRef,
                mapOf(
                    "userId" to uid,
                    "plan" to UserAccountProfile.PLAN_PRO_STUDIO,
                    "billingProvider" to cleanProvider,
                    "status" to "completed",
                    "amountUsd" to cleanAmount,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val receiptSnapshot = upgradeRef.get().await()
            val transaction = receiptSnapshot.toObject(
                UpgradeTransaction::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UpgradeTransaction(
                id = upgradeId,
                userId = uid,
                plan = UserAccountProfile.PLAN_PRO_STUDIO,
                billingProvider = cleanProvider,
                status = "completed",
                amountUsd = cleanAmount
            )
            Result.success(transaction)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path, auth)
            Result.failure(e)
        }
    }

    suspend fun downgradeToFree(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val userRef = db.collection("users").document(uid)
        return try {
            val snapshot = userRef.get().await()
            if (snapshot.exists()) {
                userRef.update(
                    mapOf(
                        "plan" to UserAccountProfile.PLAN_FREE,
                        "isPremium" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path, auth)
            Result.failure(e)
        }
    }
}
