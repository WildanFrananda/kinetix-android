package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallHistoryPage
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallIceServer
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSnapshot
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.repositories.call.VoiceCallRepository
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

class FakeVoiceCallRepository : VoiceCallRepository {
    val statusState = MutableStateFlow(ChatStreamSnapshot(ChatConnectionStatus.LIVE))
    val eventFlow = MutableSharedFlow<ChatRealtimeEvent>(extraBufferCapacity = 32)
    var activeAcquisitions: Int = 0

    val defaultIceConfig = VoiceCallIceConfig(
        iceServers = persistentListOf(
            VoiceCallIceServer(
                urls = persistentListOf("turns:turn.wildanfrananda.my.id:443?transport=tcp"),
                username = "1797936900:buyer-1",
                credential = "cred",
            )
        ),
        transportPolicy = VoiceCallIceTransportPolicy.RELAY,
        expiresAtEpochMillis = 1_797_936_900_000L,
        ttlSeconds = 900,
    )

    var mintIceResponder: (ConversationId, CallId?) -> Result<VoiceCallIceConfig> = { _, _ -> Ok(defaultIceConfig) }
    var getCallResponder: (CallId) -> Result<VoiceCallSnapshot> = { callId ->
        Ok(
            VoiceCallSnapshot(
                call = VoiceCallRecord(
                    id = callId,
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
                sdpOffer = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n",
                pendingIceCandidates = persistentListOf(),
                ringExpiresAtEpochMillis = 1_797_936_040_000L,
            )
        )
    }
    var listCallsResponder: (ConversationId, CallId?, Int) -> Result<VoiceCallHistoryPage> = { _, _, _ ->
        Ok(VoiceCallHistoryPage(persistentListOf(), null))
    }
    var startCallResponder: (String, String, ConversationId, String, String) -> Result<VoiceCallCommandReply> =
        { reqId, clientCallId, convId, _, _ ->
            Ok(
                VoiceCallCommandReply(
                    correlationId = reqId,
                    status = ChatCommandStatus.ACCEPTED,
                    call = VoiceCallRecord(
                        id = CallId("call-1"),
                        conversationId = convId,
                        orderNumber = OrderNumber("ORD-2026-0419"),
                        caller = PrincipalId("buyer-1"),
                        callee = PrincipalId("merchant-1"),
                        state = VoiceCallState.INITIATED,
                        endReason = VoiceCallEndReason.UNSPECIFIED,
                        startedAtEpochMillis = 1_797_936_000_000L,
                        answeredAtEpochMillis = null,
                        endedAtEpochMillis = null,
                        durationSeconds = 0,
                        clientCallId = clientCallId,
                    ),
                    errorCode = null,
                    duplicate = false,
                    iceConfig = defaultIceConfig,
                )
            )
        }
    var ringCallResponder: (String, CallId, String) -> Result<VoiceCallCommandReply> = { reqId, _, _ ->
        Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, null))
    }
    var acceptCallResponder: (String, CallId, String, String) -> Result<VoiceCallCommandReply> = { reqId, _, _, _ ->
        Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, defaultIceConfig))
    }
    var rejectCallResponder: (String, CallId, String) -> Result<VoiceCallCommandReply> = { reqId, _, _ ->
        Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, null))
    }
    var cancelCallResponder: (String, CallId) -> Result<VoiceCallCommandReply> = { reqId, _ ->
        Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, null))
    }
    var endCallResponder: (String, CallId, VoiceCallEndReason) -> Result<VoiceCallCommandReply> = { reqId, _, _ ->
        Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, null))
    }
    var sendIceResponder: (String, CallId, String, VoiceCallIceCandidate) -> Result<VoiceCallCommandReply> =
        { reqId, _, _, _ ->
            Ok(VoiceCallCommandReply(reqId, ChatCommandStatus.ACCEPTED, null, null, false, null))
        }

    val startCallRecords = mutableListOf<ConversationId>()
    val ringCallIds = mutableListOf<CallId>()
    val acceptedCallIds = mutableListOf<CallId>()
    val rejectedCallIds = mutableListOf<CallId>()
    val cancelledCallIds = mutableListOf<CallId>()
    val endedCalls = mutableListOf<Pair<CallId, VoiceCallEndReason>>()
    val relayedCandidates = mutableListOf<VoiceCallIceCandidate>()

    override val connectionStatus: StateFlow<ChatStreamSnapshot> = statusState.asStateFlow()

    override val realtimeEvents: Flow<ChatRealtimeEvent> = eventFlow.asSharedFlow()

    override fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot> = flow {
        activeAcquisitions += 1
        try {
            statusState.collect { emit(it) }
        } finally {
            activeAcquisitions -= 1
        }
    }

    override suspend fun mintIceServers(
        conversationId: ConversationId,
        callId: CallId?,
    ): Result<VoiceCallIceConfig> = mintIceResponder(conversationId, callId)

    override suspend fun getCall(
        callId: CallId,
    ): Result<VoiceCallSnapshot> = getCallResponder(callId)

    override suspend fun listCalls(
        conversationId: ConversationId,
        before: CallId?,
        limit: Int,
    ): Result<VoiceCallHistoryPage> = listCallsResponder(conversationId, before, limit)

    override suspend fun startCall(
        clientReqId: String,
        clientCallId: String,
        conversationId: ConversationId,
        callerSessionId: String,
        sdpOffer: String,
    ): Result<VoiceCallCommandReply> {
        startCallRecords.add(conversationId)
        return startCallResponder(clientReqId, clientCallId, conversationId, callerSessionId, sdpOffer)
    }

    override suspend fun ringCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply> {
        ringCallIds.add(callId)
        return ringCallResponder(clientReqId, callId, calleeSessionId)
    }

    override suspend fun acceptCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
        sdpAnswer: String,
    ): Result<VoiceCallCommandReply> {
        acceptedCallIds.add(callId)
        return acceptCallResponder(clientReqId, callId, calleeSessionId, sdpAnswer)
    }

    override suspend fun rejectCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply> {
        rejectedCallIds.add(callId)
        return rejectCallResponder(clientReqId, callId, calleeSessionId)
    }

    override suspend fun cancelCall(
        clientReqId: String,
        callId: CallId,
    ): Result<VoiceCallCommandReply> {
        cancelledCallIds.add(callId)
        return cancelCallResponder(clientReqId, callId)
    }

    override suspend fun endCall(
        clientReqId: String,
        callId: CallId,
        reason: VoiceCallEndReason,
    ): Result<VoiceCallCommandReply> {
        endedCalls.add(callId to reason)
        return endCallResponder(clientReqId, callId, reason)
    }

    override suspend fun sendIceCandidate(
        clientReqId: String,
        callId: CallId,
        sessionId: String,
        candidate: VoiceCallIceCandidate,
    ): Result<VoiceCallCommandReply> {
        relayedCandidates.add(candidate)
        return sendIceResponder(clientReqId, callId, sessionId, candidate)
    }
}
