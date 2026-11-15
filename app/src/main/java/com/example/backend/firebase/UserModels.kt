package com.example.backend.firebase

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class UserAccountProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val studioHandle: String = "",
    val plan: String = PLAN_FREE,
    @get:PropertyName("isPremium")
    @set:PropertyName("isPremium")
    var isPremium: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val PLAN_FREE = "free"
        const val PLAN_PRO_STUDIO = "pro_studio"
    }
}

@IgnoreExtraProperties
data class UpgradeTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val plan: String = UserAccountProfile.PLAN_PRO_STUDIO,
    val billingProvider: String = "google_play_billing",
    val status: String = "completed",
    val amountUsd: Double = 9.99,
    @ServerTimestamp val createdAt: Timestamp? = null
)
