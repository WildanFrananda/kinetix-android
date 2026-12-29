package com.kinetix.shop.repositories.call

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallHistoryPage
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallSnapshot
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface VoiceCallRepository {
    val connectionStatus: StateFlow<ChatStreamSnapshot>

    val realtimeEvents: Flow<ChatRealtimeEvent>

    fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot>

    suspend fun mintIceServers(
        conversationId: ConversationId,
        callId: CallId? = null,
    ): Result<VoiceCallIceConfig>

    suspend fun getCall(
        callId: CallId,
    ): Result<VoiceCallSnapshot>

    suspend fun listCalls(
        conversationId: ConversationId,
        before: CallId? = null,
        limit: Int = NetworkPolicy.COMMUNICATION_DEFAULT_PAGE_SIZE,
    ): Result<VoiceCallHistoryPage>

    suspend fun startCall(
        clientReqId: String,
        clientCallId: String,
        conversationId: ConversationId,
        callerSessionId: String,
        sdpOffer: String,
    ): Result<VoiceCallCommandReply>

    suspend fun ringCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply>

    suspend fun acceptCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
        sdpAnswer: String,
    ): Result<VoiceCallCommandReply>

    suspend fun rejectCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply>

    suspend fun cancelCall(
        clientReqId: String,
        callId: CallId,
    ): Result<VoiceCallCommandReply>

    suspend fun endCall(
        clientReqId: String,
        callId: CallId,
        reason: VoiceCallEndReason,
    ): Result<VoiceCallCommandReply>

    suspend fun sendIceCandidate(
        clientReqId: String,
        callId: CallId,
        sessionId: String,
        candidate: VoiceCallIceCandidate,
    ): Result<VoiceCallCommandReply>
}
