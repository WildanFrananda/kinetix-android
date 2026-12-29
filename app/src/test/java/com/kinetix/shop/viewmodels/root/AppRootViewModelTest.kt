package com.kinetix.shop.viewmodels.root

import com.kinetix.shop.fakes.FakeFeatureFlagProvider
import com.kinetix.shop.fakes.FakeOutboxSyncScheduler
import com.kinetix.shop.fakes.FakePendingTransactionStore
import com.kinetix.shop.fakes.FakePushNotificationRepository
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.fakes.FakeVoiceCallRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.call.IncomingCallWakeup
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallRealtimeSignalEvent
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSignalEvent
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.DeviceVerificationChallenge
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.services.notification.PushMessageHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CompletableDeferred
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
class AppRootViewModelTest {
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
    fun refreshesFlagsAtStartupAndForegroundAndExposesForceUpdateState() = runTest(testDispatcher) {
        val featureFlags = FakeFeatureFlagProvider(forceUpdateRequired = false)
        val viewModel = AppRootViewModel(
            sessionRepository = FakeSessionRepository(),
            featureFlagProvider = featureFlags,
            pendingTransactionStore = FakePendingTransactionStore(),
        )
        advanceUntilIdle()
        assertFalse(viewModel.forceUpdateRequired.value)

        featureFlags.forceUpdateRequired = true
        viewModel.onAppForegrounded()
        advanceUntilIdle()
        assertTrue(viewModel.forceUpdateRequired.value)
    }

    @Test
    fun appliesActivatedForceUpdateImmediatelyBeforeDelayedRefreshCompletes() = runTest(testDispatcher) {
        val refreshGate = CompletableDeferred<Boolean>()
        val activatedProvider = object : FeatureFlagProvider {
            override fun isForceUpdateRequired(currentVersionCode: Int): Boolean = true
            override fun isCheckoutEnabled(): Boolean = true
            override fun isWalletTopUpEnabled(): Boolean = true
            override fun isLiveTrackingEnabled(): Boolean = true
            override fun isOutboxSyncEnabled(): Boolean = true
            override suspend fun refreshFlags(): Boolean = refreshGate.await()
        }

        val viewModel = AppRootViewModel(
            sessionRepository = FakeSessionRepository(),
            featureFlagProvider = activatedProvider,
            pendingTransactionStore = FakePendingTransactionStore(),
        )

        assertTrue(viewModel.forceUpdateRequired.value)

        refreshGate.complete(true)
        advanceUntilIdle()
        assertTrue(viewModel.forceUpdateRequired.value)
    }

    @Test
    fun surfacesUnfinishedTopUpCountForSignedInBuyerOnlyAndClearsOnSwitchOrSignOut() = runTest(testDispatcher) {
        val buyerOne = StoredSession(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(1L),
            principalId = PrincipalId("buyer-1"),
            email = "one@kinetix.test",
            role = "customer",
        )
        val buyerTwo = buyerOne.copy(
            accountId = AccountId(2L),
            principalId = PrincipalId("buyer-2"),
            email = "two@kinetix.test",
        )

        val pendingStore = FakePendingTransactionStore()
        pendingStore.createAttempt(
            idempotencyKey = IdempotencyKey("k-unknown"),
            principalId = buyerOne.principalId,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = """{"amount":50000,"paymentMethod":"MIDTRANS_QRIS"}""",
        )
        pendingStore.updateOutcome(
            idempotencyKey = IdempotencyKey("k-unknown"),
            state = PendingTransactionState.UNKNOWN_OUTCOME,
            referenceNumber = null,
            lastKnownStatus = null,
        )
        pendingStore.createAttempt(
            idempotencyKey = IdempotencyKey("k-awaiting"),
            principalId = buyerOne.principalId,
            operationType = PendingTransactionOperationType.TOP_UP,
            requestBodyJson = """{"amount":100000,"paymentMethod":"MIDTRANS_QRIS"}""",
        )
        pendingStore.updateOutcome(
            idempotencyKey = IdempotencyKey("k-awaiting"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            referenceNumber = "TOPUP-1",
            lastKnownStatus = "PENDING",
        )
        pendingStore.createAttempt(
            idempotencyKey = IdempotencyKey("k-checkout-unknown"),
            principalId = buyerOne.principalId,
            operationType = PendingTransactionOperationType.CHECKOUT,
            requestBodyJson = """{"shippingAddress":"Jl. Test","recipientName":"A","recipientPhone":"0812"}""",
        )
        pendingStore.updateOutcome(
            idempotencyKey = IdempotencyKey("k-checkout-unknown"),
            state = PendingTransactionState.UNKNOWN_OUTCOME,
            referenceNumber = "ORD-1",
            lastKnownStatus = "IN_PROGRESS",
        )

        val sessionRepo = FakeSessionRepository(initialSession = buyerOne)
        val viewModel = AppRootViewModel(
            sessionRepository = sessionRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
            pendingTransactionStore = pendingStore,
        )
        advanceUntilIdle()
        assertEquals(1, viewModel.unfinishedTopUpCount.value)
        assertEquals(1, viewModel.unfinishedCheckoutCount.value)

        sessionRepo.updateSession(buyerTwo)
        advanceUntilIdle()
        assertEquals(0, viewModel.unfinishedTopUpCount.value)
        assertEquals(0, viewModel.unfinishedCheckoutCount.value)

        sessionRepo.updateSession(buyerOne)
        advanceUntilIdle()
        assertEquals(1, viewModel.unfinishedTopUpCount.value)
        assertEquals(1, viewModel.unfinishedCheckoutCount.value)

        viewModel.signOut()
        advanceUntilIdle()
        assertEquals(0, viewModel.unfinishedTopUpCount.value)
        assertEquals(0, viewModel.unfinishedCheckoutCount.value)
    }

    @Test
    fun schedulesOutboxDrainWhenSignedInAndOnForegroundReturn() = runTest(testDispatcher) {
        val buyer = StoredSession(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(1L),
            principalId = PrincipalId("buyer-1"),
            email = "one@kinetix.test",
            role = "customer",
        )
        val scheduler = FakeOutboxSyncScheduler()
        val viewModel = AppRootViewModel(
            sessionRepository = FakeSessionRepository(initialSession = buyer),
            featureFlagProvider = FakeFeatureFlagProvider(outboxSyncEnabled = true),
            pendingTransactionStore = FakePendingTransactionStore(),
            outboxSyncScheduler = scheduler,
        )
        advanceUntilIdle()
        assertEquals(1, scheduler.scheduleCount)

        viewModel.onAppForegrounded()
        advanceUntilIdle()
        assertEquals(2, scheduler.scheduleCount)
    }

    @Test
    fun triggersPushDeviceRegistrationOnSignInAndForegroundReturn() = runTest(testDispatcher) {
        val buyer = StoredSession(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(1L),
            principalId = PrincipalId("buyer-1"),
            email = "one@kinetix.test",
            role = "customer",
        )
        val pushRepository = FakePushNotificationRepository()
        val noOpMessageHandler = object : PushMessageHandler {
            override val latestVerificationChallenge: StateFlow<DeviceVerificationChallenge?> =
                MutableStateFlow(null)
            override val pendingDeepLinkOrderId: StateFlow<OrderId?> = MutableStateFlow(null)
            override val pendingIncomingCall: StateFlow<IncomingCallWakeup?> = MutableStateFlow(null)
            override fun onNewDeviceToken(token: String) {}
            override fun onDataMessageReceived(data: Map<String, String>) {}
            override fun clearVerificationChallenge() {}
            override fun onNotificationOrderDeepLink(rawOrderId: String?) {}
            override fun consumePendingDeepLinkOrderId() {}
            override fun onIncomingCallDeepLink(wakeup: IncomingCallWakeup?) {}
            override fun consumePendingIncomingCall() {}
        }
        val viewModel = AppRootViewModel(
            sessionRepository = FakeSessionRepository(initialSession = buyer),
            featureFlagProvider = FakeFeatureFlagProvider(outboxSyncEnabled = true),
            pendingTransactionStore = FakePendingTransactionStore(),
            outboxSyncScheduler = FakeOutboxSyncScheduler(),
            pushMessageHandler = noOpMessageHandler,
            pushNotificationRepository = pushRepository,
        )
        advanceUntilIdle()
        assertEquals(1, pushRepository.registerCalls)

        viewModel.onAppForegrounded()
        advanceUntilIdle()
        assertEquals(2, pushRepository.registerCalls)
    }

    @Test
    fun routesIncomingMqttVoiceCallSignalToPendingIncomingCall() = runTest(testDispatcher) {
        val buyer = StoredSession(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(1L),
            principalId = PrincipalId("buyer-1"),
            email = "one@kinetix.test",
            role = "customer",
        )
        val voiceRepo = FakeVoiceCallRepository()
        val incomingState = MutableStateFlow<IncomingCallWakeup?>(null)
        val capturingHandler = object : PushMessageHandler {
            override val latestVerificationChallenge: StateFlow<DeviceVerificationChallenge?> =
                MutableStateFlow(null)
            override val pendingDeepLinkOrderId: StateFlow<OrderId?> = MutableStateFlow(null)
            override val pendingIncomingCall: StateFlow<IncomingCallWakeup?> = incomingState
            override fun onNewDeviceToken(token: String) {}
            override fun onDataMessageReceived(data: Map<String, String>) {}
            override fun clearVerificationChallenge() {}
            override fun onNotificationOrderDeepLink(rawOrderId: String?) {}
            override fun consumePendingDeepLinkOrderId() {}
            override fun onIncomingCallDeepLink(wakeup: IncomingCallWakeup?) {
                incomingState.value = wakeup
            }
            override fun consumePendingIncomingCall() {
                incomingState.value = null
            }
        }
        val viewModel = AppRootViewModel(
            sessionRepository = FakeSessionRepository(initialSession = buyer),
            featureFlagProvider = FakeFeatureFlagProvider(),
            pendingTransactionStore = FakePendingTransactionStore(),
            outboxSyncScheduler = FakeOutboxSyncScheduler(),
            pushMessageHandler = capturingHandler,
            pushNotificationRepository = FakePushNotificationRepository(),
            voiceCallRepository = voiceRepo,
        )
        advanceUntilIdle()

        voiceRepo.eventFlow.emit(
            VoiceCallRealtimeSignalEvent(
                VoiceCallSignalEvent(
                    kind = VoiceCallEventKind.INCOMING,
                    call = VoiceCallRecord(
                        id = CallId("call-live-1"),
                        conversationId = ConversationId("conv-1"),
                        orderNumber = OrderNumber("ORD-2026-0419"),
                        caller = PrincipalId("courier-1"),
                        callee = PrincipalId("buyer-1"),
                        state = VoiceCallState.RINGING,
                        endReason = VoiceCallEndReason.UNSPECIFIED,
                        startedAtEpochMillis = 1_797_936_000_000L,
                        answeredAtEpochMillis = null,
                        endedAtEpochMillis = null,
                        durationSeconds = 0,
                        clientCallId = "cc-1",
                    ),
                    fromSessionId = "courier-sess",
                    targetSessionId = "",
                    sdp = null,
                    iceCandidate = null,
                    expiresAtEpochMillis = 1_797_936_040_000L,
                )
            )
        )
        advanceUntilIdle()

        assertEquals(CallId("call-live-1"), viewModel.pendingIncomingCall.value?.callId)
        assertEquals(PrincipalId("courier-1"), viewModel.pendingIncomingCall.value?.callerPrincipalId)
    }
}
