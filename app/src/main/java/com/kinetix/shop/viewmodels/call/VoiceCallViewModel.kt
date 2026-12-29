package com.kinetix.shop.viewmodels.call

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallMediaState
import com.kinetix.shop.models.call.VoiceCallRealtimeSignalEvent
import com.kinetix.shop.models.call.VoiceCallSignalEvent
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.repositories.call.VoiceCallRepository
import com.kinetix.shop.repositories.chat.ChatRepository
import com.kinetix.shop.services.call.VoiceCallAudioEngine
import com.kinetix.shop.services.call.VoiceCallAudioEngineListener
import com.kinetix.shop.services.notification.NotificationDisplayer
import com.kinetix.shop.state.call.VoiceCallPhase
import com.kinetix.shop.state.call.VoiceCallUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class VoiceCallViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val voiceCallRepository: VoiceCallRepository,
    private val chatRepository: ChatRepository,
    private val audioEngine: VoiceCallAudioEngine,
    private val notificationDisplayer: NotificationDisplayer,
    private val requestIdGenerator: RequestIdGenerator,
    private val clock: Clock,
) : ViewModel() {
    private val initialConversationId: ConversationId? = savedStateHandle
        .get<String>("conversationId")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let(::ConversationId)
    private val initialCallId: CallId? = savedStateHandle
        .get<String>("callId")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let(::CallId)
    private val initialCounterpart = PrincipalId(
        savedStateHandle.get<String>("counterpartPrincipalId").orEmpty().trim(),
    )
    private val initialOrderNumber: OrderNumber? = savedStateHandle
        .get<String>("orderNumber")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let(::OrderNumber)
    private val initialRole: ChatCounterpartRole = parseRole(
        savedStateHandle.get<String>("counterpartRole").orEmpty(),
    )
    private val initialIncoming: Boolean = savedStateHandle.get<Boolean>("isIncoming") ?: false

    private val localSessionId: String = "and-${requestIdGenerator.newRequestId().replace("-", "").take(20)}"
    private val pendingLocalCandidates = mutableListOf<VoiceCallIceCandidate>()
    private val pendingRemoteCandidates = mutableListOf<VoiceCallIceCandidate>()

    private var remoteSdpOffer: String? = null
    private var hasStartedInitialFlow: Boolean = false
    private var permissionRequestedOnce: Boolean = false
    private var connectionJob: Job? = null
    private var eventsJob: Job? = null
    private var ringTimerJob: Job? = null
    private var durationTimerJob: Job? = null
    private var activeFlowJob: Job? = null

    private val mutableUiState = MutableStateFlow(
        VoiceCallUiState(
            phase = if (initialIncoming) VoiceCallPhase.INCOMING_RINGING else VoiceCallPhase.PREPARING,
            conversationId = initialConversationId,
            callId = initialCallId,
            counterpartPrincipalId = initialCounterpart,
            counterpartRole = initialRole,
            orderNumber = initialOrderNumber,
            isIncoming = initialIncoming,
            connectionStatus = voiceCallRepository.connectionStatus.value.connectionStatus,
        ),
    )
    val uiState: StateFlow<VoiceCallUiState> = mutableUiState.asStateFlow()

    private val engineListener = object : VoiceCallAudioEngineListener {
        override fun onLocalIceCandidate(
            candidate: VoiceCallIceCandidate,
        ) {
            viewModelScope.launch {
                handleLocalIceCandidate(candidate)
            }
        }

        override fun onMediaStateChanged(
            state: VoiceCallMediaState,
        ) {
            viewModelScope.launch {
                mutableUiState.value = mutableUiState.value.copy(mediaState = state)
            }
        }
    }

    fun onScreenStarted() {
        if (connectionJob?.isActive != true) {
            connectionJob = viewModelScope.launch {
                voiceCallRepository.acquireRealtimeConnection().collect { snapshot ->
                    mutableUiState.value = mutableUiState.value.copy(
                        connectionStatus = snapshot.connectionStatus,
                    )
                }
            }
        }
        if (eventsJob?.isActive != true) {
            eventsJob = viewModelScope.launch {
                voiceCallRepository.realtimeEvents.collect { event ->
                    handleRealtimeEvent(event)
                }
            }
        }
    }

    fun onScreenStopped() {
        if (mutableUiState.value.phase == VoiceCallPhase.ENDED ||
            mutableUiState.value.phase == VoiceCallPhase.PERMISSION_REQUIRED
        ) {
            connectionJob?.cancel()
            connectionJob = null
            eventsJob?.cancel()
            eventsJob = null
        }
    }

    fun syncMicrophonePermission(
        isGranted: Boolean,
        shouldShowRationale: Boolean,
    ) {
        val permanentlyDenied = !isGranted && permissionRequestedOnce && !shouldShowRationale
        val current = mutableUiState.value
        mutableUiState.value = current.copy(
            isMicrophonePermissionGranted = isGranted,
            shouldShowPermissionRationale = shouldShowRationale,
            isPermissionPermanentlyDenied = permanentlyDenied,
        )

        if (!hasStartedInitialFlow) {
            if (current.isIncoming) {
                hasStartedInitialFlow = true
                hydrateIncomingCall()
            } else if (isGranted) {
                hasStartedInitialFlow = true
                startOutgoingCall()
            } else {
                mutableUiState.value = mutableUiState.value.copy(
                    phase = VoiceCallPhase.PERMISSION_REQUIRED,
                )
            }
        }
    }

    fun onMicrophonePermissionResult(
        granted: Boolean,
        shouldShowRationale: Boolean,
    ) {
        permissionRequestedOnce = true
        val permanentlyDenied = !granted && !shouldShowRationale
        val current = mutableUiState.value
        mutableUiState.value = current.copy(
            isMicrophonePermissionGranted = granted,
            shouldShowPermissionRationale = shouldShowRationale,
            isPermissionPermanentlyDenied = permanentlyDenied,
            failure = if (granted) null else ClientValidationFailure(ClientValidationReason.VOICE_CALL_MICROPHONE_REQUIRED),
        )

        if (!granted) {
            if (!current.isIncoming) {
                mutableUiState.value = mutableUiState.value.copy(
                    phase = VoiceCallPhase.PERMISSION_REQUIRED,
                )
            }
            return
        }

        if (current.isIncoming && current.phase == VoiceCallPhase.INCOMING_RINGING) {
            acceptIncomingCall()
        } else if (!current.isIncoming &&
            (current.phase == VoiceCallPhase.PERMISSION_REQUIRED || current.phase == VoiceCallPhase.ENDED)
        ) {
            hasStartedInitialFlow = true
            startOutgoingCall()
        }
    }

    fun startOutgoingCall() {
        val current = mutableUiState.value
        if (!current.isMicrophonePermissionGranted) {
            mutableUiState.value = current.copy(
                phase = VoiceCallPhase.PERMISSION_REQUIRED,
                failure = ClientValidationFailure(ClientValidationReason.VOICE_CALL_MICROPHONE_REQUIRED),
            )
            return
        }
        val orderNum = current.orderNumber
        if (orderNum == null || orderNum.value.isBlank()) {
            finishCallLocally(
                callState = VoiceCallState.FAILED,
                endReason = VoiceCallEndReason.FAILED,
                failure = ClientValidationFailure(ClientValidationReason.VOICE_CALL_ORDER_REQUIRED),
            )
            return
        }

        activeFlowJob?.cancel()
        activeFlowJob = viewModelScope.launch {
            pendingLocalCandidates.clear()
            pendingRemoteCandidates.clear()
            mutableUiState.value = mutableUiState.value.copy(
                phase = VoiceCallPhase.PREPARING,
                isIncoming = false,
                callId = null,
                callState = VoiceCallState.INITIATED,
                endReason = VoiceCallEndReason.UNSPECIFIED,
                elapsedSeconds = 0,
                remainingRingSeconds = NetworkPolicy.VOICE_CALL_RING_TIMEOUT_SECONDS.toInt(),
                answeredElsewhere = false,
                failure = null,
            )

            var conversationId = mutableUiState.value.conversationId
            if (conversationId == null) {
                val counterpart = mutableUiState.value.counterpartPrincipalId
                if (counterpart.value.isBlank()) {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID),
                    )
                    return@launch
                }
                when (val opened = chatRepository.openConversation(counterpart, orderNum)) {
                    is Ok -> {
                        conversationId = opened.value.id
                        mutableUiState.value = mutableUiState.value.copy(
                            conversationId = conversationId,
                        )
                    }
                    is Err -> {
                        finishCallLocally(
                            callState = VoiceCallState.FAILED,
                            endReason = VoiceCallEndReason.FAILED,
                            failure = opened.failure,
                        )
                        return@launch
                    }
                }
            }

            loadRecentCalls(conversationId)

            val iceConfig = when (val minted = voiceCallRepository.mintIceServers(conversationId)) {
                is Ok -> minted.value
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = minted.failure,
                    )
                    return@launch
                }
            }

            mutableUiState.value = mutableUiState.value.copy(
                transportPolicy = iceConfig.transportPolicy,
                phase = VoiceCallPhase.OUTGOING_DIALING,
            )

            val sdpOffer = when (val offerResult = audioEngine.createOffer(iceConfig, engineListener)) {
                is Ok -> offerResult.value
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = offerResult.failure,
                    )
                    return@launch
                }
            }

            val clientReqId = requestIdGenerator.newRequestId()
            val clientCallId = requestIdGenerator.newRequestId()
            when (
                val reply = voiceCallRepository.startCall(
                    clientReqId = clientReqId,
                    clientCallId = clientCallId,
                    conversationId = conversationId,
                    callerSessionId = localSessionId,
                    sdpOffer = sdpOffer,
                )
            ) {
                is Ok -> {
                    val record = reply.value.call
                    if (record == null) {
                        finishCallLocally(
                            callState = VoiceCallState.FAILED,
                            endReason = VoiceCallEndReason.FAILED,
                            failure = null,
                        )
                        return@launch
                    }
                    if (record.state.isTerminal) {
                        finishCallLocally(
                            callState = record.state,
                            endReason = record.endReason,
                            failure = null,
                        )
                        return@launch
                    }
                    mutableUiState.value = mutableUiState.value.copy(
                        callId = record.id,
                        callState = record.state,
                        phase = if (record.state == VoiceCallState.RINGING) {
                            VoiceCallPhase.OUTGOING_RINGING
                        } else {
                            VoiceCallPhase.OUTGOING_DIALING
                        },
                        transportPolicy = reply.value.iceConfig?.transportPolicy ?: iceConfig.transportPolicy,
                    )
                    startRingCountdown(
                        expiresAtEpochMillis = clock.nowEpochMillis() +
                            NetworkPolicy.VOICE_CALL_RING_TIMEOUT_SECONDS * NetworkPolicy.ONE_SECOND_MILLIS,
                    )
                    flushPendingLocalCandidates(record.id)
                }
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = reply.failure,
                    )
                }
            }
        }
    }

    fun acceptIncomingCall() {
        val current = mutableUiState.value
        val callId = current.callId ?: return
        val conversationId = current.conversationId ?: return
        if (!current.isMicrophonePermissionGranted) {
            mutableUiState.value = current.copy(
                failure = ClientValidationFailure(ClientValidationReason.VOICE_CALL_MICROPHONE_REQUIRED),
            )
            return
        }

        notificationDisplayer.cancelIncomingCallNotification(callId)
        activeFlowJob?.cancel()
        activeFlowJob = viewModelScope.launch {
            mutableUiState.value = mutableUiState.value.copy(
                phase = VoiceCallPhase.CONNECTING,
                failure = null,
            )

            var offer = remoteSdpOffer
            if (offer.isNullOrBlank()) {
                when (val fetched = voiceCallRepository.getCall(callId)) {
                    is Ok -> {
                        if (fetched.value.call.state.isTerminal) {
                            finishCallLocally(
                                callState = fetched.value.call.state,
                                endReason = fetched.value.call.endReason,
                                failure = null,
                            )
                            return@launch
                        }
                        offer = fetched.value.sdpOffer
                        remoteSdpOffer = offer
                        pendingRemoteCandidates.addAll(fetched.value.pendingIceCandidates)
                    }
                    is Err -> {
                        finishCallLocally(
                            callState = VoiceCallState.FAILED,
                            endReason = VoiceCallEndReason.FAILED,
                            failure = fetched.failure,
                        )
                        return@launch
                    }
                }
            }

            val resolvedOffer = offer
            if (resolvedOffer.isNullOrBlank()) {
                finishCallLocally(
                    callState = VoiceCallState.FAILED,
                    endReason = VoiceCallEndReason.FAILED,
                    failure = ClientValidationFailure(ClientValidationReason.VOICE_CALL_INVALID_SDP),
                )
                return@launch
            }

            val iceConfig = when (val minted = voiceCallRepository.mintIceServers(conversationId, callId)) {
                is Ok -> minted.value
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = minted.failure,
                    )
                    return@launch
                }
            }

            mutableUiState.value = mutableUiState.value.copy(
                transportPolicy = iceConfig.transportPolicy,
            )

            val earlyRemote = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()

            val answerSdp = when (
                val answerResult = audioEngine.acceptOfferAndCreateAnswer(
                    iceConfig = iceConfig,
                    remoteSdpOffer = resolvedOffer,
                    pendingRemoteCandidates = earlyRemote,
                    listener = engineListener,
                )
            ) {
                is Ok -> answerResult.value
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = answerResult.failure,
                    )
                    return@launch
                }
            }

            when (
                val reply = voiceCallRepository.acceptCall(
                    clientReqId = requestIdGenerator.newRequestId(),
                    callId = callId,
                    calleeSessionId = localSessionId,
                    sdpAnswer = answerSdp,
                )
            ) {
                is Ok -> {
                    ringTimerJob?.cancel()
                    mutableUiState.value = mutableUiState.value.copy(
                        phase = VoiceCallPhase.ACTIVE,
                        callState = VoiceCallState.ACTIVE,
                        failure = null,
                    )
                    startDurationTicker()
                    flushPendingLocalCandidates(callId)
                }
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = reply.failure,
                    )
                }
            }
        }
    }

    fun declineIncomingCall() {
        val callId = mutableUiState.value.callId
        if (callId != null) {
            notificationDisplayer.cancelIncomingCallNotification(callId)
            viewModelScope.launch {
                voiceCallRepository.rejectCall(
                    clientReqId = requestIdGenerator.newRequestId(),
                    callId = callId,
                    calleeSessionId = localSessionId,
                )
            }
        }
        finishCallLocally(
            callState = VoiceCallState.REJECTED,
            endReason = VoiceCallEndReason.REJECTED,
            failure = null,
        )
    }

    fun endOrCancelCall() {
        val current = mutableUiState.value
        val callId = current.callId
        if (callId != null) {
            notificationDisplayer.cancelIncomingCallNotification(callId)
            val isPreAnswerCaller = !current.isIncoming &&
                (current.phase == VoiceCallPhase.OUTGOING_DIALING || current.phase == VoiceCallPhase.OUTGOING_RINGING)
            viewModelScope.launch {
                if (isPreAnswerCaller) {
                    voiceCallRepository.cancelCall(
                        clientReqId = requestIdGenerator.newRequestId(),
                        callId = callId,
                    )
                } else {
                    voiceCallRepository.endCall(
                        clientReqId = requestIdGenerator.newRequestId(),
                        callId = callId,
                        reason = VoiceCallEndReason.HANGUP,
                    )
                }
            }
        }
        val finalState = if (!current.isIncoming &&
            (current.phase == VoiceCallPhase.OUTGOING_DIALING || current.phase == VoiceCallPhase.OUTGOING_RINGING)
        ) {
            VoiceCallState.CANCELLED
        } else {
            VoiceCallState.ENDED
        }
        val finalReason = if (finalState == VoiceCallState.CANCELLED) {
            VoiceCallEndReason.CANCELLED
        } else {
            VoiceCallEndReason.HANGUP
        }
        finishCallLocally(
            callState = finalState,
            endReason = finalReason,
            failure = null,
        )
    }

    fun toggleMute() {
        val nextMuted = !mutableUiState.value.isMuted
        audioEngine.setMuted(nextMuted)
        mutableUiState.value = mutableUiState.value.copy(isMuted = nextMuted)
    }

    fun toggleSpeaker() {
        val nextSpeaker = !mutableUiState.value.isSpeakerEnabled
        audioEngine.setSpeakerphoneEnabled(nextSpeaker)
        mutableUiState.value = mutableUiState.value.copy(isSpeakerEnabled = nextSpeaker)
    }

    override fun onCleared() {
        ringTimerJob?.cancel()
        durationTimerJob?.cancel()
        audioEngine.close()
    }

    private fun hydrateIncomingCall() {
        val callId = mutableUiState.value.callId ?: return
        activeFlowJob?.cancel()
        activeFlowJob = viewModelScope.launch {
            when (val fetched = voiceCallRepository.getCall(callId)) {
                is Ok -> {
                    val snapshot = fetched.value
                    val record = snapshot.call
                    if (record.state.isTerminal) {
                        notificationDisplayer.cancelIncomingCallNotification(callId)
                        finishCallLocally(
                            callState = record.state,
                            endReason = record.endReason,
                            failure = null,
                        )
                        return@launch
                    }
                    remoteSdpOffer = snapshot.sdpOffer
                    pendingRemoteCandidates.clear()
                    pendingRemoteCandidates.addAll(snapshot.pendingIceCandidates)
                    mutableUiState.value = mutableUiState.value.copy(
                        phase = VoiceCallPhase.INCOMING_RINGING,
                        conversationId = record.conversationId,
                        callId = record.id,
                        counterpartPrincipalId = record.caller,
                        orderNumber = record.orderNumber,
                        callState = record.state,
                    )
                    startRingCountdown(snapshot.ringExpiresAtEpochMillis)
                    loadRecentCalls(record.conversationId)
                    voiceCallRepository.ringCall(
                        clientReqId = requestIdGenerator.newRequestId(),
                        callId = record.id,
                        calleeSessionId = localSessionId,
                    )
                }
                is Err -> {
                    finishCallLocally(
                        callState = VoiceCallState.FAILED,
                        endReason = VoiceCallEndReason.FAILED,
                        failure = fetched.failure,
                    )
                }
            }
        }
    }

    private fun loadRecentCalls(
        conversationId: ConversationId,
    ) {
        viewModelScope.launch {
            val result = voiceCallRepository.listCalls(conversationId = conversationId, limit = 10)
            if (result is Ok) {
                mutableUiState.value = mutableUiState.value.copy(
                    recentCalls = result.value.calls,
                )
            }
        }
    }

    private suspend fun handleLocalIceCandidate(
        candidate: VoiceCallIceCandidate,
    ) {
        val callId = mutableUiState.value.callId
        if (callId == null) {
            pendingLocalCandidates.add(candidate)
            return
        }
        voiceCallRepository.sendIceCandidate(
            clientReqId = requestIdGenerator.newRequestId(),
            callId = callId,
            sessionId = localSessionId,
            candidate = candidate,
        )
    }

    private suspend fun flushPendingLocalCandidates(
        callId: CallId,
    ) {
        val buffered = pendingLocalCandidates.toList()
        pendingLocalCandidates.clear()
        for (candidate in buffered) {
            voiceCallRepository.sendIceCandidate(
                clientReqId = requestIdGenerator.newRequestId(),
                callId = callId,
                sessionId = localSessionId,
                candidate = candidate,
            )
        }
    }

    private suspend fun handleRealtimeEvent(
        event: ChatRealtimeEvent,
    ) {
        val signal = (event as? VoiceCallRealtimeSignalEvent)?.signal ?: return
        val currentCallId = mutableUiState.value.callId
        if (currentCallId != null && signal.call.id != currentCallId) {
            return
        }
        if (signal.targetSessionId.isNotBlank() && signal.targetSessionId != localSessionId) {
            return
        }
        handleSignalForActiveCall(signal)
    }

    private suspend fun handleSignalForActiveCall(
        signal: VoiceCallSignalEvent,
    ) {
        when (signal.kind) {
            VoiceCallEventKind.RINGING -> {
                if (mutableUiState.value.phase == VoiceCallPhase.OUTGOING_DIALING) {
                    mutableUiState.value = mutableUiState.value.copy(
                        phase = VoiceCallPhase.OUTGOING_RINGING,
                        callState = VoiceCallState.RINGING,
                    )
                }
            }
            VoiceCallEventKind.ACCEPTED -> {
                val answerSdp = signal.sdp
                if (!answerSdp.isNullOrBlank()) {
                    ringTimerJob?.cancel()
                    mutableUiState.value = mutableUiState.value.copy(
                        phase = VoiceCallPhase.CONNECTING,
                    )
                    when (val applied = audioEngine.applyRemoteAnswer(answerSdp)) {
                        is Ok -> {
                            mutableUiState.value = mutableUiState.value.copy(
                                phase = VoiceCallPhase.ACTIVE,
                                callState = VoiceCallState.ACTIVE,
                            )
                            startDurationTicker()
                            val queuedRemote = pendingRemoteCandidates.toList()
                            pendingRemoteCandidates.clear()
                            for (cand in queuedRemote) {
                                audioEngine.addRemoteIceCandidate(cand)
                            }
                        }
                        is Err -> {
                            finishCallLocally(
                                callState = VoiceCallState.FAILED,
                                endReason = VoiceCallEndReason.FAILED,
                                failure = applied.failure,
                            )
                        }
                    }
                }
            }
            VoiceCallEventKind.ICE_CANDIDATE -> {
                val candidate = signal.iceCandidate ?: return
                if (mutableUiState.value.phase == VoiceCallPhase.ACTIVE ||
                    mutableUiState.value.phase == VoiceCallPhase.CONNECTING
                ) {
                    audioEngine.addRemoteIceCandidate(candidate)
                } else {
                    pendingRemoteCandidates.add(candidate)
                }
            }
            VoiceCallEventKind.REJECTED -> {
                finishCallLocally(
                    callState = VoiceCallState.REJECTED,
                    endReason = VoiceCallEndReason.REJECTED,
                    failure = null,
                )
            }
            VoiceCallEventKind.CANCELLED -> {
                notificationDisplayer.cancelIncomingCallNotification(signal.call.id)
                finishCallLocally(
                    callState = VoiceCallState.CANCELLED,
                    endReason = VoiceCallEndReason.CANCELLED,
                    failure = null,
                )
            }
            VoiceCallEventKind.ENDED -> {
                notificationDisplayer.cancelIncomingCallNotification(signal.call.id)
                finishCallLocally(
                    callState = signal.call.state,
                    endReason = signal.call.endReason,
                    failure = null,
                )
            }
            VoiceCallEventKind.ANSWERED_ELSEWHERE -> {
                if (signal.fromSessionId != localSessionId) {
                    notificationDisplayer.cancelIncomingCallNotification(signal.call.id)
                    mutableUiState.value = mutableUiState.value.copy(answeredElsewhere = true)
                    finishCallLocally(
                        callState = VoiceCallState.ENDED,
                        endReason = VoiceCallEndReason.UNSPECIFIED,
                        failure = null,
                    )
                }
            }
            else -> Unit
        }
    }

    private fun startRingCountdown(
        expiresAtEpochMillis: Long,
    ) {
        ringTimerJob?.cancel()
        ringTimerJob = viewModelScope.launch {
            while (true) {
                val remaining = ((expiresAtEpochMillis - clock.nowEpochMillis()) / NetworkPolicy.ONE_SECOND_MILLIS)
                    .toInt()
                    .coerceAtLeast(0)
                mutableUiState.value = mutableUiState.value.copy(
                    remainingRingSeconds = remaining,
                )
                if (remaining <= 0) {
                    finishCallLocally(
                        callState = VoiceCallState.MISSED,
                        endReason = VoiceCallEndReason.MISSED,
                        failure = null,
                    )
                    return@launch
                }
                delay(NetworkPolicy.ONE_SECOND_MILLIS.milliseconds)
            }
        }
    }

    private fun startDurationTicker() {
        durationTimerJob?.cancel()
        durationTimerJob = viewModelScope.launch {
            while (mutableUiState.value.phase == VoiceCallPhase.ACTIVE) {
                delay(NetworkPolicy.ONE_SECOND_MILLIS.milliseconds)
                val next = mutableUiState.value.elapsedSeconds + 1
                mutableUiState.value = mutableUiState.value.copy(elapsedSeconds = next)
                if (next >= NetworkPolicy.VOICE_CALL_MAX_DURATION_SECONDS) {
                    finishCallLocally(
                        callState = VoiceCallState.ENDED,
                        endReason = VoiceCallEndReason.MAX_DURATION,
                        failure = null,
                    )
                    return@launch
                }
            }
        }
    }

    private fun finishCallLocally(
        callState: VoiceCallState,
        endReason: VoiceCallEndReason,
        failure: Failure?,
    ) {
        ringTimerJob?.cancel()
        ringTimerJob = null
        durationTimerJob?.cancel()
        durationTimerJob = null
        audioEngine.close()
        mutableUiState.value = mutableUiState.value.copy(
            phase = VoiceCallPhase.ENDED,
            callState = callState,
            endReason = endReason,
            mediaState = VoiceCallMediaState.CLOSED,
            isMuted = false,
            isSpeakerEnabled = false,
            failure = failure,
        )
        mutableUiState.value.conversationId?.let { convId ->
            loadRecentCalls(convId)
        }
    }

    private fun parseRole(
        rawRole: String,
    ): ChatCounterpartRole {
        return when (rawRole.trim().uppercase()) {
            "SELLER" -> ChatCounterpartRole.SELLER
            "COURIER" -> ChatCounterpartRole.COURIER
            else -> ChatCounterpartRole.PARTICIPANT
        }
    }
}
