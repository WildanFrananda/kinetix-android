package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.repositories.notification.PushNotificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakePushNotificationRepository(
    initialSnapshot: PushDeviceRegistrationSnapshot = PushDeviceRegistrationSnapshot(),
) : PushNotificationRepository {
    private val mutableSnapshot = MutableStateFlow(initialSnapshot)
    override val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot> =
        mutableSnapshot.asStateFlow()

    var permissionRequested: Boolean = false
    var registerCalls: Int = 0
    var forcedRegisterCalls: Int = 0
    var registerHandler: suspend (Boolean) -> Result<PushDeviceRegistrationSnapshot> = {
        Ok(mutableSnapshot.value)
    }

    fun emitSnapshot(
        snapshot: PushDeviceRegistrationSnapshot,
    ) {
        mutableSnapshot.value = snapshot
    }

    override suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot {
        return mutableSnapshot.value
    }

    override suspend fun registerDeviceIfNeeded(
        force: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        registerCalls += 1
        if (force) {
            forcedRegisterCalls += 1
        }
        val result = registerHandler(force)
        if (result is Ok) {
            mutableSnapshot.value = result.value
        }
        return result
    }

    override suspend fun hasRequestedPermission(): Boolean {
        return permissionRequested
    }

    override suspend fun markPermissionRequested() {
        permissionRequested = true
    }
}
