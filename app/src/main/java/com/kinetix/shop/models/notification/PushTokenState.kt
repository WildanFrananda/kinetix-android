package com.kinetix.shop.models.notification

import androidx.compose.runtime.Immutable
import com.kinetix.shop.models.ids.PrincipalId

@Immutable
data class PushTokenState(
    val currentToken: String? = null,
    val registeredToken: String? = null,
    val registeredPrincipalId: PrincipalId? = null,
    val pendingForgetToken: String? = null,
    val pendingForgetPrincipalId: PrincipalId? = null,
    val pendingVerificationToken: String? = null,
    val pendingVerificationPrincipalId: PrincipalId? = null,
    val pendingVerificationExpiresAtIso: String? = null,
    val pendingChallengeNonce: String? = null,
    val pendingChallengeExpiresAtIso: String? = null,
    val lastRejectedNonce: String? = null,
    val retryAfterEpochSeconds: Long? = null,
    val permissionRequestedOnce: Boolean = false,
)
