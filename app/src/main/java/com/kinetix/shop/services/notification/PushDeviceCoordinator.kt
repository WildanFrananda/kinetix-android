package com.kinetix.shop.services.notification

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import kotlinx.coroutines.flow.StateFlow

interface PushDeviceCoordinator {
    val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot>

    suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot

    suspend fun registerDeviceIfNeeded(
        force: Boolean = false,
    ): Result<PushDeviceRegistrationSnapshot>

    suspend fun onTokenRotated(
        newToken: String,
    ): Result<PushDeviceRegistrationSnapshot>

    suspend fun handleVerificationChallenge(
        nonce: String,
        expiresAtIso: String,
    ): Result<PushDeviceRegistrationSnapshot>

    suspend fun flushPendingVerificationChallenge(): OutboxFlushOutcome

    suspend fun hasRequestedPermission(): Boolean

    suspend fun markPermissionRequested()
}
