package com.kinetix.shop.repositories.notification

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import kotlinx.coroutines.flow.StateFlow

interface PushNotificationRepository {
    val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot>

    suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot

    suspend fun registerDeviceIfNeeded(
        force: Boolean = false,
    ): Result<PushDeviceRegistrationSnapshot>

    suspend fun hasRequestedPermission(): Boolean

    suspend fun markPermissionRequested()
}
