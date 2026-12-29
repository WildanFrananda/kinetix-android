package com.kinetix.shop.viewmodels.call

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.fakes.FakeChatRepository
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeNotificationDisplayer
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeVoiceCallAudioEngine
import com.kinetix.shop.fakes.FakeVoiceCallRepository
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallRealtimeSignalEvent
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSignalEvent
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.state.call.VoiceCallPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceCallViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildRecord(
        callId: String = "call-1",
        state: VoiceCallState = VoiceCallState.ACTIVE,
        endReason: VoiceCallEndReason = VoiceCallEndReason.UNSPECIFIED,
    ): VoiceCallRecord {
        return VoiceCallRecord(
            id = CallId(callId),
            conversationId = ConversationId("conv-1"),
            orderNumber = OrderNumber("ORD-2026-0419"),
            caller = PrincipalId("buyer-1"),
            callee = PrincipalId("merchant-1"),
            state = state,
            endReason = endReason,
            startedAtEpochMillis = 1_797_936_000_000L,
            answeredAtEpochMillis = null,
            endedAtEpochMillis = null,
            durationSeconds = 0,
            clientCallId = "cc-1",
        )
    }

    @Test
    fun outgoingCallEnforcesMicGateNegotiatesWebRtcAndHandlesMuteSpeakerAndHangup() = runTest(testDispatcher) {
        val voiceRepo = FakeVoiceCallRepository()
        val chatRepo = FakeChatRepository()
        val audioEngine = FakeVoiceCallAudioEngine()
        val notifications = FakeNotificationDisplayer()
        val clock = FakeClock(1_797_936_000L)

        val viewModel = VoiceCallViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "conversationId" to "conv-1",
                    "counterpartPrincipalId" to "merchant-1",
                    "orderNumber" to "ORD-2026-0419",
                    "counterpartRole" to "SELLER",
                    "isIncoming" to false,
                )
            ),
            voiceCallRepository = voiceRepo,
            chatRepository = chatRepo,
            audioEngine = audioEngine,
            notificationDisplayer = notifications,
            requestIdGenerator = FakeRequestIdGenerator(),
            clock = clock,
        )

        viewModel.onScreenStarted()
        viewModel.syncMicrophonePermission(isGranted = false, shouldShowRationale = false)
        runCurrent()
        assertEquals(VoiceCallPhase.PERMISSION_REQUIRED, viewModel.uiState.value.phase)
        assertTrue(voiceRepo.startCallRecords.isEmpty())

        viewModel.onMicrophonePermissionResult(granted = true, shouldShowRationale = false)
        runCurrent()
        assertEquals(VoiceCallPhase.OUTGOING_DIALING, viewModel.uiState.value.phase)
        assertEquals(CallId("call-1"), viewModel.uiState.value.callId)
        assertEquals(1, voiceRepo.startCallRecords.size)

        val localCand = VoiceCallIceCandidate("candidate:1 1 udp 1 1.2.3.4 9 typ relay", "0", 0)
        audioEngine.activeListener?.onLocalIceCandidate(localCand)
        runCurrent()
        assertEquals(1, voiceRepo.relayedCandidates.size)

        voiceRepo.eventFlow.emit(
            VoiceCallRealtimeSignalEvent(
                VoiceCallSignalEvent(
                    kind = VoiceCallEventKind.RINGING,
                    call = buildRecord(state = VoiceCallState.RINGING),
                    fromSessionId = "seller-sess",
                    targetSessionId = "",
                    sdp = null,
                    iceCandidate = null,
                    expiresAtEpochMillis = 0L,
                )
            )
        )
        runCurrent()
        assertEquals(VoiceCallPhase.OUTGOING_RINGING, viewModel.uiState.value.phase)

        val answerSdp = "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n"
        voiceRepo.eventFlow.emit(
            VoiceCallRealtimeSignalEvent(
                VoiceCallSignalEvent(
                    kind = VoiceCallEventKind.ACCEPTED,
                    call = buildRecord(state = VoiceCallState.ACTIVE),
                    fromSessionId = "seller-sess",
                    targetSessionId = "",
                    sdp = answerSdp,
                    iceCandidate = null,
                    expiresAtEpochMillis = 0L,
                )
            )
        )
        runCurrent()
        assertEquals(VoiceCallPhase.ACTIVE, viewModel.uiState.value.phase)
        assertEquals(answerSdp, audioEngine.lastRemoteAnswer)

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(3, viewModel.uiState.value.elapsedSeconds)

        viewModel.toggleMute()
        assertTrue(viewModel.uiState.value.isMuted)
        assertTrue(audioEngine.mutedState)

        viewModel.toggleSpeaker()
        assertTrue(viewModel.uiState.value.isSpeakerEnabled)
        assertTrue(audioEngine.speakerEnabledState)

        viewModel.endOrCancelCall()
        runCurrent()
        assertEquals(VoiceCallPhase.ENDED, viewModel.uiState.value.phase)
        assertEquals(VoiceCallEndReason.HANGUP, viewModel.uiState.value.endReason)
        assertEquals(1, voiceRepo.endedCalls.size)
        assertFalse(viewModel.uiState.value.isMuted)
        assertTrue(audioEngine.closeCalls >= 1)
    }

    @Test
    fun incomingCallHydratesViaGetCallRingsAcceptsAndHandlesAnsweredElsewhere() = runTest(testDispatcher) {
        val voiceRepo = FakeVoiceCallRepository()
        val chatRepo = FakeChatRepository()
        val audioEngine = FakeVoiceCallAudioEngine()
        val notifications = FakeNotificationDisplayer()
        val clock = FakeClock(1_797_936_000L)

        val viewModel = VoiceCallViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "conversationId" to "conv-1",
                    "callId" to "call-in-1",
                    "counterpartPrincipalId" to "courier-1",
                    "orderNumber" to "ORD-2026-0419",
                    "counterpartRole" to "COURIER",
                    "isIncoming" to true,
                )
            ),
            voiceCallRepository = voiceRepo,
            chatRepository = chatRepo,
            audioEngine = audioEngine,
            notificationDisplayer = notifications,
            requestIdGenerator = FakeRequestIdGenerator(),
            clock = clock,
        )

        viewModel.onScreenStarted()
        viewModel.syncMicrophonePermission(isGranted = true, shouldShowRationale = false)
        runCurrent()
        assertEquals(VoiceCallPhase.INCOMING_RINGING, viewModel.uiState.value.phase)
        assertEquals(listOf(CallId("call-in-1")), voiceRepo.ringCallIds)

        viewModel.acceptIncomingCall()
        runCurrent()
        assertEquals(VoiceCallPhase.ACTIVE, viewModel.uiState.value.phase)
        assertEquals(listOf(CallId("call-in-1")), voiceRepo.acceptedCallIds)
        assertEquals(listOf(CallId("call-in-1")), notifications.cancelledCallIds)

        voiceRepo.eventFlow.emit(
            VoiceCallRealtimeSignalEvent(
                VoiceCallSignalEvent(
                    kind = VoiceCallEventKind.ANSWERED_ELSEWHERE,
                    call = buildRecord(callId = "call-in-1", state = VoiceCallState.ENDED),
                    fromSessionId = "other-device-session",
                    targetSessionId = "",
                    sdp = null,
                    iceCandidate = null,
                    expiresAtEpochMillis = 0L,
                )
            )
        )
        runCurrent()
        assertTrue(viewModel.uiState.value.answeredElsewhere)
        assertEquals(VoiceCallPhase.ENDED, viewModel.uiState.value.phase)
    }

    @Test
    fun outgoingCallSurfacesNotPermittedErrorAndRingTimeoutMarksMissed() = runTest(testDispatcher) {
        val voiceRepo = FakeVoiceCallRepository()
        voiceRepo.mintIceResponder = { _, _ -> Err(ForbiddenFailure("CHAT_CALL_NOT_PERMITTED")) }
        val viewModel = VoiceCallViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "conversationId" to "conv-1",
                    "counterpartPrincipalId" to "merchant-1",
                    "orderNumber" to "ORD-2026-0419",
                    "counterpartRole" to "SELLER",
                    "isIncoming" to false,
                )
            ),
            voiceCallRepository = voiceRepo,
            chatRepository = FakeChatRepository(),
            audioEngine = FakeVoiceCallAudioEngine(),
            notificationDisplayer = FakeNotificationDisplayer(),
            requestIdGenerator = FakeRequestIdGenerator(),
            clock = FakeClock(1_797_936_000L),
        )

        viewModel.syncMicrophonePermission(isGranted = true, shouldShowRationale = false)
        runCurrent()
        assertEquals(VoiceCallPhase.ENDED, viewModel.uiState.value.phase)
        assertEquals(ForbiddenFailure("CHAT_CALL_NOT_PERMITTED"), viewModel.uiState.value.failure)

        val ringClock = FakeClock(1_797_936_000L)
        val timeoutRepo = FakeVoiceCallRepository()
        val timeoutVm = VoiceCallViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "conversationId" to "conv-1",
                    "counterpartPrincipalId" to "merchant-1",
                    "orderNumber" to "ORD-2026-0419",
                    "counterpartRole" to "SELLER",
                    "isIncoming" to false,
                )
            ),
            voiceCallRepository = timeoutRepo,
            chatRepository = FakeChatRepository(),
            audioEngine = FakeVoiceCallAudioEngine(),
            notificationDisplayer = FakeNotificationDisplayer(),
            requestIdGenerator = FakeRequestIdGenerator(),
            clock = ringClock,
        )
        timeoutVm.syncMicrophonePermission(isGranted = true, shouldShowRationale = false)
        runCurrent()
        ringClock.currentEpochSeconds = 1_797_936_041L
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(VoiceCallPhase.ENDED, timeoutVm.uiState.value.phase)
        assertEquals(VoiceCallState.MISSED, timeoutVm.uiState.value.callState)
        assertEquals(VoiceCallEndReason.MISSED, timeoutVm.uiState.value.endReason)
    }
}
