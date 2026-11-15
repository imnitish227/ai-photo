package com.example.backend.firebase

import com.example.base.FirestoreEmulatorTestBase
import com.google.common.truth.Truth.assertThat
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import java.util.UUID
import kotlin.test.assertFailsWith

class FirestoreUserRepositoryRuleTest : FirestoreEmulatorTestBase() {

    private fun uniqueEmail(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().take(8)}@test.com"

    @Test
    fun registerUserProfile_authenticatedOwner_createsProfileAndObservesUpdates() = runBlocking {
        val aliceEmail = uniqueEmail("alice")
        val aliceUid = signInTestUser(aliceEmail)
        val repository = FirestoreUserRepository(firestore, auth)

        val registerResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.registerUserProfile(
                displayName = "Alice Studio",
                studioHandle = "@alice_art",
                emailOverride = aliceEmail
            )
        }
        assertThat(registerResult.isSuccess).isTrue()
        val created = registerResult.getOrThrow()
        assertThat(created.userId).isEqualTo(aliceUid)
        assertThat(created.plan).isEqualTo(UserAccountProfile.PLAN_FREE)
        assertThat(created.isPremium).isFalse()

        val observed = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeUserProfile(aliceUid).first { it != null && it.userId == aliceUid }
        }
        assertThat(observed?.displayName).isEqualTo("Alice Studio")
        assertThat(observed?.studioHandle).isEqualTo("@alice_art")
    }

    @Test
    fun upgradeToPro_registeredOwner_updatesPlanAndRecordsUpgradeReceipt() = runBlocking {
        val aliceEmail = uniqueEmail("alice_pro")
        val aliceUid = signInTestUser(aliceEmail)
        val repository = FirestoreUserRepository(firestore, auth)

        val regResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.registerUserProfile(
                displayName = "Alice Pro",
                studioHandle = "@alicepro",
                emailOverride = aliceEmail
            )
        }
        assertThat(regResult.isSuccess).isTrue()

        val upgradeResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.upgradeToPro(billingProvider = "google_play_billing", amountUsd = 9.99)
        }
        assertThat(upgradeResult.isSuccess).isTrue()
        val receipt = upgradeResult.getOrThrow()
        assertThat(receipt.id).isNotEmpty()
        assertThat(receipt.plan).isEqualTo(UserAccountProfile.PLAN_PRO_STUDIO)

        val profile = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.getUserProfile(aliceUid).getOrThrow()
        }
        assertThat(profile?.isPremium).isTrue()
        assertThat(profile?.plan).isEqualTo(UserAccountProfile.PLAN_PRO_STUDIO)

        val receipts = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeUpgrades(aliceUid).first { list -> list.any { it.id == receipt.id } }
        }
        assertThat(receipts.map { it.id }).contains(receipt.id)
    }

    @Test
    fun getUserProfile_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceEmail = uniqueEmail("alice_iso")
        val aliceUid = signInTestUser(aliceEmail)
        val aliceRepo = FirestoreUserRepository(firestore, auth)
        withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.registerUserProfile("Alice Iso", "@aliceiso", aliceEmail).getOrThrow()
        }

        signInTestUser(uniqueEmail("bob_iso"))
        val bobRepo = FirestoreUserRepository(firestore, auth)
        val exception = assertFailsWith<FirebaseFirestoreException> {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                bobRepo.getUserProfile(aliceUid).getOrThrow()
            }
        }
        assertThat(exception.code).isEqualTo(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    }

    @Test
    fun observeUserProfile_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = FirestoreUserRepository(firestore, auth)

        val exception = assertFailsWith<Exception> {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeUserProfile("some_user_uid").first()
            }
        }
        val firestoreException = checkNotNull(exception.unwrapFirestoreException()) {
            "Expected nested FirebaseFirestoreException, got $exception"
        }
        assertThat(firestoreException.code).isEqualTo(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    }

    @Test
    fun observeUpgrades_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repository = FirestoreUserRepository(firestore, auth)

        val exception = assertFailsWith<Exception> {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeUpgrades("some_user_uid").first()
            }
        }
        val firestoreException = checkNotNull(exception.unwrapFirestoreException()) {
            "Expected nested FirebaseFirestoreException, got $exception"
        }
        assertThat(firestoreException.code).isEqualTo(FirebaseFirestoreException.Code.PERMISSION_DENIED)
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
