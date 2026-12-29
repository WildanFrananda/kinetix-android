package com.kinetix.shop.models.notification

import androidx.compose.runtime.Immutable
import com.kinetix.shop.models.ids.PrincipalId

@Immutable
data class PushDeviceRegistrationSnapshot(
    val isPushConfigured: Boolean = false,
    val status: PushRegistrationStatus = PushRegistrationStatus.NOT_CONFIGURED,
    val currentToken: String? = null,
    val registeredPrincipalId: PrincipalId? = null,
    val verificationExpiresAtIso: String? = null,
    val retryAfterEpochSeconds: Long? = null,
)
