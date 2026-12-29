package com.kinetix.shop.repositories.notification

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.services.notification.PushDeviceCoordinator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow

@Singleton
class PushNotificationRepositoryImpl @Inject constructor(
    private val pushDeviceCoordinator: PushDeviceCoordinator,
) : PushNotificationRepository {
    override val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot> =
        pushDeviceCoordinator.registrationSnapshot

    override suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot {
        return pushDeviceCoordinator.refreshLocalSnapshot()
    }

    override suspend fun registerDeviceIfNeeded(
        force: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        return pushDeviceCoordinator.registerDeviceIfNeeded(force = force)
    }

    override suspend fun hasRequestedPermission(): Boolean {
        return pushDeviceCoordinator.hasRequestedPermission()
    }

    override suspend fun markPermissionRequested() {
        pushDeviceCoordinator.markPermissionRequested()
    }
}
