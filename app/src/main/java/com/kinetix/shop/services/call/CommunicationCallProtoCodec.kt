package com.kinetix.shop.services.call

import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceConfig
import com.kinetix.shop.models.call.VoiceCallIceServer
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallRecord
import com.kinetix.shop.models.call.VoiceCallSignalEvent
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList

@Singleton
class CommunicationCallProtoCodec @Inject constructor() {
    fun encodeStartCallCommand(
        clientReqId: String,
        clientCallId: String,
        conversationId: ConversationId,
        callerSessionId: String,
        sdpOffer: String,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, clientCallId)
            writeStringField(this, 2, conversationId.value)
            writeStringField(this, 3, callerSessionId)
            writeStringField(this, 4, sdpOffer)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 2, action)
    }

    fun encodeRingCallCommand(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
            writeStringField(this, 2, calleeSessionId)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 3, action)
    }

    fun encodeAcceptCallCommand(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
        sdpAnswer: String,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
            writeStringField(this, 2, calleeSessionId)
            writeStringField(this, 3, sdpAnswer)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 4, action)
    }

    fun encodeRejectCallCommand(
        clientReqId: String,
        callId: CallId,
        calleeSessionId: String,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
            writeStringField(this, 2, calleeSessionId)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 5, action)
    }

    fun encodeCancelCallCommand(
        clientReqId: String,
        callId: CallId,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 6, action)
    }

    fun encodeEndCallCommand(
        clientReqId: String,
        callId: CallId,
        reason: VoiceCallEndReason,
    ): ByteArray {
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
            val wireReason = endReasonToWire(reason)
            if (wireReason != 0L) {
                writeVarintField(this, 2, wireReason)
            }
        }.toByteArray()
        return wrapCallCommand(clientReqId, 7, action)
    }

    fun encodeSendIceCandidateCommand(
        clientReqId: String,
        callId: CallId,
        sessionId: String,
        candidate: VoiceCallIceCandidate,
    ): ByteArray {
        val candBytes = ByteArrayOutputStream().apply {
            writeStringField(this, 1, candidate.candidate)
            writeStringField(this, 2, candidate.sdpMid)
            if (candidate.sdpMlineIndex != 0) {
                writeVarintField(this, 3, candidate.sdpMlineIndex.toLong())
            }
        }.toByteArray()
        val action = ByteArrayOutputStream().apply {
            writeStringField(this, 1, callId.value)
            writeStringField(this, 2, sessionId)
            writeBytesField(this, 3, candBytes)
        }.toByteArray()
        return wrapCallCommand(clientReqId, 8, action)
    }

    fun decodeCallCommandReply(
        bytes: ByteArray,
    ): VoiceCallCommandReply? {
        val cursor = ProtoCursor(bytes, 0, bytes.size)
        var status = ChatCommandStatus.UNSPECIFIED
        var callRecord: VoiceCallRecord? = null
        var error = ""
        var duplicate = false
        var iceConfig: VoiceCallIceConfig? = null

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_VARINT) return null
                    status = parseCommandStatus(cursor.readVarint() ?: return null)
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    val sub = cursor.readSubCursor() ?: return null
                    callRecord = readCallRecord(sub) ?: return null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    error = cursor.readString() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_VARINT) return null
                    duplicate = (cursor.readVarint() ?: return null) != 0L
                }
                5 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    val sub = cursor.readSubCursor() ?: return null
                    iceConfig = readIceServerConfig(sub) ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        return VoiceCallCommandReply(
            correlationId = "",
            status = status,
            call = callRecord,
            errorCode = error.takeIf { it.isNotBlank() },
            duplicate = duplicate,
            iceConfig = iceConfig,
        )
    }

    fun decodeCallEvent(
        bytes: ByteArray,
    ): VoiceCallSignalEvent? {
        val cursor = ProtoCursor(bytes, 0, bytes.size)
        var kind = VoiceCallEventKind.UNSPECIFIED
        var callRecord: VoiceCallRecord? = null
        var fromSessionId = ""
        var targetSessionId = ""
        var sdp: String? = null
        var iceCandidate: VoiceCallIceCandidate? = null
        var expiresAtMs = 0L

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_VARINT) return null
                    kind = parseEventKind(cursor.readVarint() ?: return null)
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    val sub = cursor.readSubCursor() ?: return null
                    callRecord = readCallRecord(sub) ?: return null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    fromSessionId = cursor.readString() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    targetSessionId = cursor.readString() ?: return null
                }
                5 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    sdp = cursor.readString() ?: return null
                }
                6 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    val sub = cursor.readSubCursor() ?: return null
                    iceCandidate = readIceCandidate(sub) ?: return null
                }
                7 -> {
                    if (wireType != WIRE_VARINT) return null
                    expiresAtMs = cursor.readVarint() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        val resolvedCall = callRecord ?: return null
        return VoiceCallSignalEvent(
            kind = kind,
            call = resolvedCall,
            fromSessionId = fromSessionId,
            targetSessionId = targetSessionId,
            sdp = sdp,
            iceCandidate = iceCandidate,
            expiresAtEpochMillis = expiresAtMs,
        )
    }

    private fun wrapCallCommand(
        clientReqId: String,
        actionFieldNumber: Int,
        actionBytes: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, clientReqId)
        writeBytesField(out, actionFieldNumber, actionBytes)
        return out.toByteArray()
    }

    private fun readCallRecord(
        cursor: ProtoCursor,
    ): VoiceCallRecord? {
        var id = ""
        var conversationId = ""
        var orderNumber = ""
        var caller = ""
        var callee = ""
        var state = VoiceCallState.UNSPECIFIED
        var endReason = VoiceCallEndReason.UNSPECIFIED
        var startedAtMs = 0L
        var answeredAtMs: Long? = null
        var endedAtMs: Long? = null
        var durationSeconds = 0
        var clientCallId = ""

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    id = cursor.readString() ?: return null
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    conversationId = cursor.readString() ?: return null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    orderNumber = cursor.readString() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    caller = cursor.readString() ?: return null
                }
                5 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    callee = cursor.readString() ?: return null
                }
                6 -> {
                    if (wireType != WIRE_VARINT) return null
                    state = parseCallState(cursor.readVarint() ?: return null)
                }
                7 -> {
                    if (wireType != WIRE_VARINT) return null
                    endReason = parseEndReason(cursor.readVarint() ?: return null)
                }
                8 -> {
                    if (wireType != WIRE_VARINT) return null
                    startedAtMs = cursor.readVarint() ?: return null
                }
                9 -> {
                    if (wireType != WIRE_VARINT) return null
                    answeredAtMs = cursor.readVarint() ?: return null
                }
                10 -> {
                    if (wireType != WIRE_VARINT) return null
                    endedAtMs = cursor.readVarint() ?: return null
                }
                11 -> {
                    if (wireType != WIRE_VARINT) return null
                    durationSeconds = (cursor.readVarint() ?: return null).toInt().coerceAtLeast(0)
                }
                12 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    clientCallId = cursor.readString() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        if (id.isBlank() || conversationId.isBlank() || caller.isBlank() || callee.isBlank()) {
            return null
        }

        return VoiceCallRecord(
            id = CallId(id),
            conversationId = ConversationId(conversationId),
            orderNumber = OrderNumber(orderNumber),
            caller = PrincipalId(caller),
            callee = PrincipalId(callee),
            state = state,
            endReason = endReason,
            startedAtEpochMillis = startedAtMs,
            answeredAtEpochMillis = answeredAtMs,
            endedAtEpochMillis = endedAtMs,
            durationSeconds = durationSeconds,
            clientCallId = clientCallId,
        )
    }

    private fun readIceServerConfig(
        cursor: ProtoCursor,
    ): VoiceCallIceConfig? {
        val servers = mutableListOf<VoiceCallIceServer>()
        var policy = VoiceCallIceTransportPolicy.RELAY
        var expiresAtMs = 0L
        var ttlSeconds = 900

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    val sub = cursor.readSubCursor() ?: return null
                    servers.add(readIceServer(sub) ?: return null)
                }
                2 -> {
                    if (wireType != WIRE_VARINT) return null
                    val raw = cursor.readVarint() ?: return null
                    policy = if (raw == 2L) {
                        VoiceCallIceTransportPolicy.ALL
                    } else {
                        VoiceCallIceTransportPolicy.RELAY
                    }
                }
                3 -> {
                    if (wireType != WIRE_VARINT) return null
                    expiresAtMs = cursor.readVarint() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_VARINT) return null
                    ttlSeconds = (cursor.readVarint() ?: return null).toInt().coerceAtLeast(1)
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        return VoiceCallIceConfig(
            iceServers = servers.toImmutableList(),
            transportPolicy = policy,
            expiresAtEpochMillis = expiresAtMs,
            ttlSeconds = ttlSeconds,
        )
    }

    private fun readIceServer(
        cursor: ProtoCursor,
    ): VoiceCallIceServer? {
        val urls = mutableListOf<String>()
        var username = ""
        var credential = ""

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    urls.add(cursor.readString() ?: return null)
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    username = cursor.readString() ?: return null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    credential = cursor.readString() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        return VoiceCallIceServer(
            urls = urls.toImmutableList(),
            username = username,
            credential = credential,
        )
    }

    private fun readIceCandidate(
        cursor: ProtoCursor,
    ): VoiceCallIceCandidate? {
        var candidate = ""
        var sdpMid = ""
        var sdpMlineIndex = 0

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    candidate = cursor.readString() ?: return null
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    sdpMid = cursor.readString() ?: return null
                }
                3 -> {
                    if (wireType != WIRE_VARINT) return null
                    sdpMlineIndex = (cursor.readVarint() ?: return null).toInt()
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        if (candidate.isBlank()) {
            return null
        }

        return VoiceCallIceCandidate(
            candidate = candidate,
            sdpMid = sdpMid,
            sdpMlineIndex = sdpMlineIndex,
        )
    }

    private fun parseCommandStatus(
        rawValue: Long,
    ): ChatCommandStatus {
        return when (rawValue) {
            1L -> ChatCommandStatus.ACCEPTED
            2L -> ChatCommandStatus.REFUSED
            else -> ChatCommandStatus.UNSPECIFIED
        }
    }

    private fun parseCallState(
        rawValue: Long,
    ): VoiceCallState {
        return when (rawValue) {
            1L -> VoiceCallState.INITIATED
            2L -> VoiceCallState.RINGING
            3L -> VoiceCallState.ACTIVE
            4L -> VoiceCallState.ENDED
            5L -> VoiceCallState.REJECTED
            6L -> VoiceCallState.CANCELLED
            7L -> VoiceCallState.MISSED
            8L -> VoiceCallState.BUSY
            9L -> VoiceCallState.FAILED
            else -> VoiceCallState.UNSPECIFIED
        }
    }

    private fun parseEndReason(
        rawValue: Long,
    ): VoiceCallEndReason {
        return when (rawValue) {
            1L -> VoiceCallEndReason.HANGUP
            2L -> VoiceCallEndReason.REJECTED
            3L -> VoiceCallEndReason.CANCELLED
            4L -> VoiceCallEndReason.MISSED
            5L -> VoiceCallEndReason.BUSY
            6L -> VoiceCallEndReason.FAILED
            7L -> VoiceCallEndReason.MAX_DURATION
            else -> VoiceCallEndReason.UNSPECIFIED
        }
    }

    private fun endReasonToWire(
        reason: VoiceCallEndReason,
    ): Long {
        return when (reason) {
            VoiceCallEndReason.UNSPECIFIED -> 0L
            VoiceCallEndReason.HANGUP -> 1L
            VoiceCallEndReason.REJECTED -> 2L
            VoiceCallEndReason.CANCELLED -> 3L
            VoiceCallEndReason.MISSED -> 4L
            VoiceCallEndReason.BUSY -> 5L
            VoiceCallEndReason.FAILED -> 6L
            VoiceCallEndReason.MAX_DURATION -> 7L
        }
    }

    private fun parseEventKind(
        rawValue: Long,
    ): VoiceCallEventKind {
        return when (rawValue) {
            1L -> VoiceCallEventKind.INCOMING
            2L -> VoiceCallEventKind.RINGING
            3L -> VoiceCallEventKind.ACCEPTED
            4L -> VoiceCallEventKind.REJECTED
            5L -> VoiceCallEventKind.CANCELLED
            6L -> VoiceCallEventKind.ENDED
            7L -> VoiceCallEventKind.ICE_CANDIDATE
            8L -> VoiceCallEventKind.ANSWERED_ELSEWHERE
            else -> VoiceCallEventKind.UNSPECIFIED
        }
    }

    private fun writeStringField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: String,
    ) {
        if (value.isEmpty()) {
            return
        }
        writeBytesField(out, fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeBytesField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        bytes: ByteArray,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or WIRE_LENGTH_DELIMITED.toLong())
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun writeVarintField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: Long,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or WIRE_VARINT.toLong())
        writeVarint(out, value)
    }

    private fun writeVarint(
        out: ByteArrayOutputStream,
        rawValue: Long,
    ) {
        var remaining = rawValue
        while ((remaining and 0x7FL.inv()) != 0L) {
            out.write(((remaining and 0x7FL) or 0x80L).toInt())
            remaining = remaining ushr 7
        }
        out.write((remaining and 0x7FL).toInt())
    }

    private class ProtoCursor(
        private val bytes: ByteArray,
        private var pos: Int,
        private val limit: Int,
    ) {
        fun hasRemaining(): Boolean = pos < limit

        fun readVarint(): Long? {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                if (pos >= limit) {
                    return null
                }
                val b = bytes[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) {
                    return result
                }
                shift += 7
            }
            return null
        }

        fun readString(): String? {
            val lengthLong = readVarint() ?: return null
            if (lengthLong < 0L || lengthLong > (limit - pos).toLong()) {
                return null
            }
            val length = lengthLong.toInt()
            val text = String(bytes, pos, length, StandardCharsets.UTF_8)
            pos += length
            return text
        }

        fun readSubCursor(): ProtoCursor? {
            val lengthLong = readVarint() ?: return null
            if (lengthLong < 0L || lengthLong > (limit - pos).toLong()) {
                return null
            }
            val length = lengthLong.toInt()
            val sub = ProtoCursor(bytes, pos, pos + length)
            pos += length
            return sub
        }

        fun skipField(
            wireType: Int,
        ): Boolean {
            return when (wireType) {
                WIRE_VARINT -> readVarint() != null
                WIRE_FIXED64 -> skipBytes(8)
                WIRE_LENGTH_DELIMITED -> {
                    val lengthLong = readVarint() ?: return false
                    if (lengthLong < 0L || lengthLong > (limit - pos).toLong()) {
                        false
                    } else {
                        pos += lengthLong.toInt()
                        true
                    }
                }
                WIRE_FIXED32 -> skipBytes(4)
                else -> false
            }
        }

        private fun skipBytes(
            count: Int,
        ): Boolean {
            if (count < 0 || pos + count > limit) {
                return false
            }
            pos += count
            return true
        }
    }

    private companion object {
        const val WIRE_VARINT = 0
        const val WIRE_FIXED64 = 1
        const val WIRE_LENGTH_DELIMITED = 2
        const val WIRE_FIXED32 = 5
    }
}
