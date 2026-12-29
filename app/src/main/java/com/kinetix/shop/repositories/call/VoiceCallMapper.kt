package com.kinetix.shop.repositories.call

import com.kinetix.shop.dto.call.CallRecordDto
import com.kinetix.shop.dto.call.GetCallResponseDto
import com.kinetix.shop.dto.call.IceCandidateDto
import com.kinetix.shop.dto.call.IceServerConfigDto
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallIceServer
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSnapshot
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.JsonPrimitive

@Singleton
class VoiceCallMapper @Inject constructor() {
    fun toIceConfig(
        dto: IceServerConfigDto,
    ): VoiceCallIceConfig {
        val servers = dto.iceServers.map { entry ->
            VoiceCallIceServer(
                urls = entry.urls.filter { it.isNotBlank() }.toImmutableList(),
                username = entry.username,
                credential = entry.credential,
            )
        }
        val policy = when (dto.transportPolicy.trim().uppercase()) {
            "ICE_TRANSPORT_POLICY_ALL",
            "ALL" -> VoiceCallIceTransportPolicy.ALL
            else -> VoiceCallIceTransportPolicy.RELAY
        }
        return VoiceCallIceConfig(
            iceServers = servers.toImmutableList(),
            transportPolicy = policy,
            expiresAtEpochMillis = parseProtoInt64(dto.expiresAtMs) ?: 0L,
            ttlSeconds = dto.ttlSeconds.coerceAtLeast(1),
        )
    }

    fun toCallRecord(
        dto: CallRecordDto,
    ): VoiceCallRecord? {
        if (dto.id.isBlank() || dto.conversationId.isBlank() || dto.caller.isBlank() || dto.callee.isBlank()) {
            return null
        }
        return VoiceCallRecord(
            id = CallId(dto.id),
            conversationId = ConversationId(dto.conversationId),
            orderNumber = OrderNumber(dto.orderNumber),
            caller = PrincipalId(dto.caller),
            callee = PrincipalId(dto.callee),
            state = parseCallState(dto.state),
            endReason = parseEndReason(dto.endReason),
            startedAtEpochMillis = parseProtoInt64(dto.startedAtMs) ?: 0L,
            answeredAtEpochMillis = parseProtoInt64(dto.answeredAtMs),
            endedAtEpochMillis = parseProtoInt64(dto.endedAtMs),
            durationSeconds = dto.durationSeconds.coerceAtLeast(0),
            clientCallId = dto.clientCallId,
        )
    }

    fun toCallSnapshot(
        dto: GetCallResponseDto,
    ): VoiceCallSnapshot? {
        val record = toCallRecord(dto.call) ?: return null
        val candidates = dto.pendingIceCandidates.mapNotNull(::toIceCandidate)
        return VoiceCallSnapshot(
            call = record,
            sdpOffer = dto.sdpOffer?.takeIf { it.isNotBlank() },
            pendingIceCandidates = candidates.toImmutableList(),
            ringExpiresAtEpochMillis = parseProtoInt64(dto.ringExpiresAtMs) ?: 0L,
        )
    }

    private fun toIceCandidate(
        dto: IceCandidateDto,
    ): VoiceCallIceCandidate? {
        if (dto.candidate.isBlank()) {
            return null
        }
        return VoiceCallIceCandidate(
            candidate = dto.candidate,
            sdpMid = dto.sdpMid,
            sdpMlineIndex = dto.sdpMlineIndex,
        )
    }

    private fun parseCallState(
        raw: String,
    ): VoiceCallState {
        return when (raw.trim().uppercase()) {
            "CALL_STATE_INITIATED", "INITIATED" -> VoiceCallState.INITIATED
            "CALL_STATE_RINGING", "RINGING" -> VoiceCallState.RINGING
            "CALL_STATE_ACTIVE", "ACTIVE" -> VoiceCallState.ACTIVE
            "CALL_STATE_ENDED", "ENDED" -> VoiceCallState.ENDED
            "CALL_STATE_REJECTED", "REJECTED" -> VoiceCallState.REJECTED
            "CALL_STATE_CANCELLED", "CANCELLED" -> VoiceCallState.CANCELLED
            "CALL_STATE_MISSED", "MISSED" -> VoiceCallState.MISSED
            "CALL_STATE_BUSY", "BUSY" -> VoiceCallState.BUSY
            "CALL_STATE_FAILED", "FAILED" -> VoiceCallState.FAILED
            else -> VoiceCallState.UNSPECIFIED
        }
    }

    private fun parseEndReason(
        raw: String,
    ): VoiceCallEndReason {
        return when (raw.trim().uppercase()) {
            "CALL_END_REASON_HANGUP", "HANGUP" -> VoiceCallEndReason.HANGUP
            "CALL_END_REASON_REJECTED", "REJECTED" -> VoiceCallEndReason.REJECTED
            "CALL_END_REASON_CANCELLED", "CANCELLED" -> VoiceCallEndReason.CANCELLED
            "CALL_END_REASON_MISSED", "MISSED" -> VoiceCallEndReason.MISSED
            "CALL_END_REASON_BUSY", "BUSY" -> VoiceCallEndReason.BUSY
            "CALL_END_REASON_FAILED", "FAILED" -> VoiceCallEndReason.FAILED
            "CALL_END_REASON_MAX_DURATION", "MAX_DURATION" -> VoiceCallEndReason.MAX_DURATION
            else -> VoiceCallEndReason.UNSPECIFIED
        }
    }

    private fun parseProtoInt64(
        primitive: JsonPrimitive?,
    ): Long? {
        val raw = primitive?.content?.trim() ?: return null
        if (raw.isEmpty()) {
            return null
        }
        return raw.toLongOrNull()
    }
}
