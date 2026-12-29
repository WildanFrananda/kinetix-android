package com.kinetix.shop.state.notification

import androidx.compose.runtime.Immutable
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot

@Immutable
data class NotificationSettingsUiState(
    val permissionStatus: NotificationPermissionStatus = NotificationPermissionStatus.NOT_REQUESTED,
    val registration: PushDeviceRegistrationSnapshot = PushDeviceRegistrationSnapshot(),
    val isSyncing: Boolean = false,
    val syncFailure: Failure? = null,
    val syncCompletedNotice: Boolean = false,
)
