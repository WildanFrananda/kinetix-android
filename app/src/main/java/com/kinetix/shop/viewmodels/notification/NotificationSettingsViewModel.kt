package com.kinetix.shop.viewmodels.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.repositories.notification.PushNotificationRepository
import com.kinetix.shop.state.notification.NotificationPermissionStatus
import com.kinetix.shop.state.notification.NotificationSettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val pushNotificationRepository: PushNotificationRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        NotificationSettingsUiState(
            registration = pushNotificationRepository.registrationSnapshot.value,
        )
    )
    val uiState: StateFlow<NotificationSettingsUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            pushNotificationRepository.refreshLocalSnapshot()
        }
        viewModelScope.launch {
            pushNotificationRepository.registrationSnapshot.collect { snapshot ->
                _uiState.update { current ->
                    current.copy(registration = snapshot)
                }
            }
        }
    }

    fun syncPermissionStatus(
        isRuntimePermissionRequired: Boolean,
        isGranted: Boolean,
        areSystemNotificationsEnabled: Boolean,
        shouldShowRationale: Boolean,
    ) {
        viewModelScope.launch {
            val hasRequestedBefore = pushNotificationRepository.hasRequestedPermission()
            val resolved = when {
                isGranted && areSystemNotificationsEnabled -> NotificationPermissionStatus.GRANTED
                !isRuntimePermissionRequired && !areSystemNotificationsEnabled ->
                    NotificationPermissionStatus.PERMANENTLY_DENIED
                isGranted && !areSystemNotificationsEnabled ->
                    NotificationPermissionStatus.PERMANENTLY_DENIED
                shouldShowRationale -> NotificationPermissionStatus.DENIED_CAN_ASK
                hasRequestedBefore -> NotificationPermissionStatus.PERMANENTLY_DENIED
                else -> NotificationPermissionStatus.NOT_REQUESTED
            }
            _uiState.update { current ->
                current.copy(permissionStatus = resolved)
            }
        }
    }

    fun onPermissionRequestResult(
        granted: Boolean,
        areSystemNotificationsEnabled: Boolean,
        shouldShowRationale: Boolean,
    ) {
        viewModelScope.launch {
            pushNotificationRepository.markPermissionRequested()
            val resolved = when {
                granted && areSystemNotificationsEnabled -> NotificationPermissionStatus.GRANTED
                granted -> NotificationPermissionStatus.PERMANENTLY_DENIED
                shouldShowRationale -> NotificationPermissionStatus.DENIED_CAN_ASK
                else -> NotificationPermissionStatus.PERMANENTLY_DENIED
            }
            _uiState.update { current ->
                current.copy(permissionStatus = resolved)
            }
            if (granted) {
                syncDeviceRegistration()
            }
        }
    }

    fun syncDeviceRegistration() {
        if (syncJob?.isActive == true) {
            return
        }
        syncJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isSyncing = true,
                    syncFailure = null,
                    syncCompletedNotice = false,
                )
            }
            when (val result = pushNotificationRepository.registerDeviceIfNeeded(force = true)) {
                is Ok -> {
                    _uiState.update { current ->
                        current.copy(
                            registration = result.value,
                            isSyncing = false,
                            syncFailure = null,
                            syncCompletedNotice = result.value.isPushConfigured,
                        )
                    }
                }
                is Err -> {
                    _uiState.update { current ->
                        current.copy(
                            isSyncing = false,
                            syncFailure = result.failure,
                            syncCompletedNotice = false,
                        )
                    }
                }
            }
        }
    }
}
