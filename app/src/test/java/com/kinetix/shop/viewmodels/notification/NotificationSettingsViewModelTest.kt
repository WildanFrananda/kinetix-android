package com.kinetix.shop.viewmodels.notification

import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakePushNotificationRepository
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.models.notification.PushRegistrationStatus
import com.kinetix.shop.state.notification.NotificationPermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationSettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun tracksPermissionStatesIncludingDeniedAndPermanentlyDeniedAndSyncsOnGrant() = runTest(testDispatcher) {
        val registeredSnapshot = PushDeviceRegistrationSnapshot(
            isPushConfigured = true,
            status = PushRegistrationStatus.REGISTERED,
            currentToken = "tok-1234567890",
            registeredPrincipalId = PrincipalId("buyer-1"),
        )
        val repository = FakePushNotificationRepository(
            initialSnapshot = PushDeviceRegistrationSnapshot(
                isPushConfigured = true,
                status = PushRegistrationStatus.UNREGISTERED,
                currentToken = "tok-1234567890",
            )
        ).apply {
            registerHandler = { Ok(registeredSnapshot) }
        }
        val viewModel = NotificationSettingsViewModel(repository)
        advanceUntilIdle()

        viewModel.syncPermissionStatus(
            isRuntimePermissionRequired = true,
            isGranted = false,
            areSystemNotificationsEnabled = false,
            shouldShowRationale = false,
        )
        advanceUntilIdle()
        assertEquals(NotificationPermissionStatus.NOT_REQUESTED, viewModel.uiState.value.permissionStatus)

        viewModel.onPermissionRequestResult(
            granted = false,
            areSystemNotificationsEnabled = false,
            shouldShowRationale = true,
        )
        advanceUntilIdle()
        assertEquals(NotificationPermissionStatus.DENIED_CAN_ASK, viewModel.uiState.value.permissionStatus)
        assertTrue(repository.permissionRequested)

        viewModel.syncPermissionStatus(
            isRuntimePermissionRequired = true,
            isGranted = false,
            areSystemNotificationsEnabled = false,
            shouldShowRationale = false,
        )
        advanceUntilIdle()
        assertEquals(NotificationPermissionStatus.PERMANENTLY_DENIED, viewModel.uiState.value.permissionStatus)

        viewModel.onPermissionRequestResult(
            granted = true,
            areSystemNotificationsEnabled = true,
            shouldShowRationale = false,
        )
        advanceUntilIdle()
        assertEquals(NotificationPermissionStatus.GRANTED, viewModel.uiState.value.permissionStatus)
        assertEquals(1, repository.forcedRegisterCalls)
        assertEquals(PushRegistrationStatus.REGISTERED, viewModel.uiState.value.registration.status)
        assertTrue(viewModel.uiState.value.syncCompletedNotice)
    }

    @Test
    fun surfacesSyncFailureWhenManualDeviceSyncFails() = runTest(testDispatcher) {
        val repository = FakePushNotificationRepository(
            initialSnapshot = PushDeviceRegistrationSnapshot(
                isPushConfigured = true,
                status = PushRegistrationStatus.UNREGISTERED,
            )
        ).apply {
            registerHandler = { Err(UnavailableFailure("SENDER_UNAVAILABLE", 30)) }
        }
        val viewModel = NotificationSettingsViewModel(repository)
        advanceUntilIdle()

        viewModel.syncDeviceRegistration()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSyncing)
        assertEquals(UnavailableFailure("SENDER_UNAVAILABLE", 30), viewModel.uiState.value.syncFailure)
        assertFalse(viewModel.uiState.value.syncCompletedNotice)
    }
}
