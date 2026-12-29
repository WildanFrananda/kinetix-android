package com.kinetix.shop.repositories.call

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.call.MintIceServersRequestDto
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallHistoryPage
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSnapshot
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.services.call.CommunicationCallProtoCodec
import com.kinetix.shop.services.call.VoiceCallValidator
import com.kinetix.shop.services.chat.ChatMqttClient
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import com.kinetix.shop.services.remote.CommunicationApiService
import com.kinetix.shop.services.session.SessionExecutionGateway
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@Singleton
class VoiceCallRepositoryImpl @Inject constructor(
    private val communicationApiService: CommunicationApiService,
    private val chatMqttClient: ChatMqttClient,
    private val callProtoCodec: CommunicationCallProtoCodec,
    private val callValidator: VoiceCallValidator,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val safeApiCaller: SafeApiCaller,
    private val errorClassifier: CommunicationErrorClassifier,
    private val mapper: VoiceCallMapper,
) : VoiceCallRepository {
    override val connectionStatus: StateFlow<ChatStreamSnapshot>
        get() = chatMqttClient.connectionStatus

    override val realtimeEvents: Flow<ChatRealtimeEvent>
        get() = chatMqttClient.events

    override fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot> {
        return chatMqttClient.acquireConnection()
    }

    override suspend fun mintIceServers(
        conversationId: ConversationId,
        callId: CallId?,
    ): Result<VoiceCallIceConfig> {
        if (conversationId.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        val request = MintIceServersRequestDto(
            conversationId = conversationId.value.trim(),
            callId = callId?.value?.trim()?.takeIf { it.isNotEmpty() },
        )
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.mintIceServers(
                        authorization = "Bearer ${session.accessToken}",
                        request = request,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, retryAfterSeconds ->
                    errorClassifier.classifyHttpError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                        retryAfterSeconds = retryAfterSeconds,
                    )
                },
                transform = { response ->
                    Ok(mapper.toIceConfig(response.ice))
                },
            )
        }
    }

    override suspend fun getCall(
        callId: CallId,
    ): Result<VoiceCallSnapshot> {
        if (callId.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.getCall(
                        authorization = "Bearer ${session.accessToken}",
                        callId = callId.value.trim(),
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, retryAfterSeconds ->
                    errorClassifier.classifyHttpError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                        retryAfterSeconds = retryAfterSeconds,
                    )
                },
                transform = { response ->
                    val mapped = mapper.toCallSnapshot(response)
                    if (mapped != null) {
                        Ok(mapped)
                    } else {
                        Err(UnreadableAnswerFailure())
                    }
                },
            )
        }
    }

    override suspend fun listCalls(
        conversationId: ConversationId,
        before: CallId?,
        limit: Int,
    ): Result<VoiceCallHistoryPage> {
        if (conversationId.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        val clampedLimit = limit.coerceIn(1, NetworkPolicy.COMMUNICATION_MAX_PAGE_SIZE)
        val normalizedBefore = before?.value?.trim()?.takeIf { it.isNotEmpty() }
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.listCalls(
                        authorization = "Bearer ${session.accessToken}",
                        conversationId = conversationId.value.trim(),
                        before = normalizedBefore,
                        limit = clampedLimit,
                    )
                },
                onErrorOverride = { statusCode, rawErrorBody, retryAfterSeconds ->
                    errorClassifier.classifyHttpError(
                        statusCode = statusCode,
                        rawErrorBody = rawErrorBody,
                        retryAfterSeconds = retryAfterSeconds,
                    )
                },
                transform = { response ->
                    val mapped = mutableListOf<VoiceCallRecord>()
                    for (item in response.calls) {
                        val parsed = mapper.toCallRecord(item)
                            ?: return@execute Err(UnreadableAnswerFailure())
                        mapped.add(parsed)
                    }
                    val cursor = if (mapped.isEmpty()) {
                        null
                    } else {
                        response.nextBefore?.trim()?.takeIf { it.isNotEmpty() }?.let(::CallId)
                    }
                    Ok(
                        VoiceCallHistoryPage(
                            calls = mapped.toImmutableList(),
                            nextBefore = cursor,
                        )
                    )
                },
            )
        }
    }

    override suspend fun startCall(
        clientReqId: String,
        clientCallId: String,
        conversationId: ConversationId,
        callerSessionId: String,
        sdpOffer: String,
    ): Result<VoiceCallCommandReply> {
        val checkedSdp = when (val sdpResult = callValidator.validateAudioOnlySdp(sdpOffer)) {
            is Ok -> sdpResult.value
            is Err -> return sdpResult
        }
        val payload = callProtoCodec.encodeStartCallCommand(
            clientReqId = clientReqId,
            clientCallId = clientCallId,
            conversationId = conversationId,
            callerSessionId = callerSessionId,
            sdpOffer = checkedSdp,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun ringCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply> {
        val payload = callProtoCodec.encodeRingCallCommand(
            clientReqId = clientReqId,
            callId = callId,
            calleeSessionId = calleeSessionId,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun acceptCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
        sdpAnswer: String,
    ): Result<VoiceCallCommandReply> {
        val checkedSdp = when (val sdpResult = callValidator.validateAudioOnlySdp(sdpAnswer)) {
            is Ok -> sdpResult.value
            is Err -> return sdpResult
        }
        val payload = callProtoCodec.encodeAcceptCallCommand(
            clientReqId = clientReqId,
            callId = callId,
            calleeSessionId = calleeSessionId,
            sdpAnswer = checkedSdp,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun rejectCall(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): Result<VoiceCallCommandReply> {
        val payload = callProtoCodec.encodeRejectCallCommand(
            clientReqId = clientReqId,
            callId = callId,
            calleeSessionId = calleeSessionId,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun cancelCall(
        clientReqId: String,
        callId: CallId,
    ): Result<VoiceCallCommandReply> {
        val payload = callProtoCodec.encodeCancelCallCommand(
            clientReqId = clientReqId,
            callId = callId,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun endCall(
        clientReqId: String,
        callId: CallId,
        reason: VoiceCallEndReason,
    ): Result<VoiceCallCommandReply> {
        val payload = callProtoCodec.encodeEndCallCommand(
            clientReqId = clientReqId,
            callId = callId,
            reason = reason,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }

    override suspend fun sendIceCandidate(
        clientReqId: String,
        callId: CallId,
        sessionId: String,
        candidate: VoiceCallIceCandidate,
    ): Result<VoiceCallCommandReply> {
        val checkedCandidate = when (val check = callValidator.validateIceCandidate(candidate)) {
            is Ok -> check.value
            is Err -> return check
        }
        val payload = callProtoCodec.encodeSendIceCandidateCommand(
            clientReqId = clientReqId,
            callId = callId,
            sessionId = sessionId,
            candidate = checkedCandidate,
        )
        return chatMqttClient.sendCallCommand(
            payload = payload,
            clientReqId = clientReqId,
        )
    }
}
