package com.kinetix.shop.services.call

import com.kinetix.shop.models.call.VoiceCallEndReason
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallIceCandidate
import com.kinetix.shop.models.call.VoiceCallIceTransportPolicy
import com.kinetix.shop.models.call.VoiceCallState
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationCallProtoCodecTest {
    private val codec = CommunicationCallProtoCodec()

    @Test
    fun encodesAllSevenCallCommandsWithExpectedProtoFieldNumbers() {
        val startBytes = codec.encodeStartCallCommand(
            clientReqId = "req-1",
            clientCallId = "cc-1",
            conversationId = ConversationId("conv-1"),
            callerSessionId = "sess-1",
            sdpOffer = "v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\n",
        )
        val startFields = parseTopLevelFields(startBytes)
        assertEquals("req-1", startFields[1]?.toString(StandardCharsets.UTF_8))
        val startInner = parseTopLevelFields(requireNotNull(startFields[2]))
        assertEquals("cc-1", startInner[1]?.toString(StandardCharsets.UTF_8))
        assertEquals("conv-1", startInner[2]?.toString(StandardCharsets.UTF_8))
        assertEquals("sess-1", startInner[3]?.toString(StandardCharsets.UTF_8))
        assertTrue(startInner[4]?.toString(StandardCharsets.UTF_8)?.contains("m=audio ") == true)

        val ringFields = parseTopLevelFields(
            codec.encodeRingCallCommand("req-2", CallId("call-1"), "sess-2")
        )
        assertEquals("req-2", ringFields[1]?.toString(StandardCharsets.UTF_8))
        val ringInner = parseTopLevelFields(requireNotNull(ringFields[3]))
        assertEquals("call-1", ringInner[1]?.toString(StandardCharsets.UTF_8))
        assertEquals("sess-2", ringInner[2]?.toString(StandardCharsets.UTF_8))

        val acceptFields = parseTopLevelFields(
            codec.encodeAcceptCallCommand("req-3", CallId("call-1"), "sess-2", "v=0\r\nm=audio 9\r\n")
        )
        val acceptInner = parseTopLevelFields(requireNotNull(acceptFields[4]))
        assertEquals("call-1", acceptInner[1]?.toString(StandardCharsets.UTF_8))
        assertEquals("sess-2", acceptInner[2]?.toString(StandardCharsets.UTF_8))
        assertEquals("v=0\r\nm=audio 9\r\n", acceptInner[3]?.toString(StandardCharsets.UTF_8))

        val rejectFields = parseTopLevelFields(
            codec.encodeRejectCallCommand("req-4", CallId("call-1"), "sess-2")
        )
        val rejectInner = parseTopLevelFields(requireNotNull(rejectFields[5]))
        assertEquals("call-1", rejectInner[1]?.toString(StandardCharsets.UTF_8))

        val cancelFields = parseTopLevelFields(
            codec.encodeCancelCallCommand("req-5", CallId("call-1"))
        )
        val cancelInner = parseTopLevelFields(requireNotNull(cancelFields[6]))
        assertEquals("call-1", cancelInner[1]?.toString(StandardCharsets.UTF_8))

        val endFields = parseTopLevelFields(
            codec.encodeEndCallCommand("req-6", CallId("call-1"), VoiceCallEndReason.HANGUP)
        )
        val endInner = parseTopLevelFields(requireNotNull(endFields[7]))
        assertEquals("call-1", endInner[1]?.toString(StandardCharsets.UTF_8))
        assertNotNull(endInner[2])

        val iceFields = parseTopLevelFields(
            codec.encodeSendIceCandidateCommand(
                clientReqId = "req-7",
                callId = CallId("call-1"),
                sessionId = "sess-1",
                candidate = VoiceCallIceCandidate("candidate:1 1 udp 1 1.2.3.4 9 typ relay", "0", 1),
            )
        )
        val iceInner = parseTopLevelFields(requireNotNull(iceFields[8]))
        assertEquals("call-1", iceInner[1]?.toString(StandardCharsets.UTF_8))
        assertEquals("sess-1", iceInner[2]?.toString(StandardCharsets.UTF_8))
        val candInner = parseTopLevelFields(requireNotNull(iceInner[3]))
        assertEquals("candidate:1 1 udp 1 1.2.3.4 9 typ relay", candInner[1]?.toString(StandardCharsets.UTF_8))
        assertEquals("0", candInner[2]?.toString(StandardCharsets.UTF_8))
    }

    @Test
    fun decodesCallCommandReplyWithCallRecordAndIceServerConfig() {
        val recordBytes = buildCallRecordBytes(
            id = "call-1",
            conversationId = "conv-1",
            orderNumber = "ORD-2026-0419",
            caller = "buyer-1",
            callee = "merchant-1",
            state = 1L,
            endReason = 0L,
            startedAtMs = 1_797_936_000_000L,
            clientCallId = "cc-1",
        )
        val serverBytes = ByteArrayOutputStream().apply {
            writeStringField(this, 1, "turns:turn.wildanfrananda.my.id:443?transport=tcp")
            writeStringField(this, 2, "1797936900:buyer-1")
            writeStringField(this, 3, "hmac-secret")
        }.toByteArray()
        val iceBytes = ByteArrayOutputStream().apply {
            writeBytesField(this, 1, serverBytes)
            writeVarintField(this, 2, 1L)
            writeVarintField(this, 3, 1_797_936_900_000L)
            writeVarintField(this, 4, 900L)
        }.toByteArray()
        val replyBytes = ByteArrayOutputStream().apply {
            writeVarintField(this, 1, 1L)
            writeBytesField(this, 2, recordBytes)
            writeVarintField(this, 4, 1L)
            writeBytesField(this, 5, iceBytes)
        }.toByteArray()

        val decoded = codec.decodeCallCommandReply(replyBytes)
        assertNotNull(decoded)
        assertEquals(ChatCommandStatus.ACCEPTED, decoded!!.status)
        assertTrue(decoded.duplicate)
        assertEquals(CallId("call-1"), decoded.call?.id)
        assertEquals(OrderNumber("ORD-2026-0419"), decoded.call?.orderNumber)
        assertEquals(VoiceCallState.INITIATED, decoded.call?.state)
        assertEquals(VoiceCallIceTransportPolicy.RELAY, decoded.iceConfig?.transportPolicy)
        assertEquals(900, decoded.iceConfig?.ttlSeconds)
        assertEquals(
            "turns:turn.wildanfrananda.my.id:443?transport=tcp",
            decoded.iceConfig?.iceServers?.single()?.urls?.single(),
        )
    }

    @Test
    fun decodesCallEventsAndRejectsMalformedPayloads() {
        val recordBytes = buildCallRecordBytes(
            id = "call-9",
            conversationId = "conv-9",
            orderNumber = "ORD-2026-0999",
            caller = "courier-1",
            callee = "buyer-1",
            state = 2L,
            endReason = 0L,
            startedAtMs = 1_797_936_000_000L,
            clientCallId = "cc-9",
        )
        val candBytes = ByteArrayOutputStream().apply {
            writeStringField(this, 1, "candidate:1 1 udp 1 1.2.3.4 9 typ relay")
            writeStringField(this, 2, "audio")
            writeVarintField(this, 3, 0L)
        }.toByteArray()
        val eventBytes = ByteArrayOutputStream().apply {
            writeVarintField(this, 1, 7L)
            writeBytesField(this, 2, recordBytes)
            writeStringField(this, 3, "sess-caller")
            writeStringField(this, 4, "sess-callee")
            writeStringField(this, 5, "v=0\r\nm=audio 9\r\n")
            writeBytesField(this, 6, candBytes)
            writeVarintField(this, 7, 1_797_936_040_000L)
        }.toByteArray()

        val decoded = codec.decodeCallEvent(eventBytes)
        assertNotNull(decoded)
        assertEquals(VoiceCallEventKind.ICE_CANDIDATE, decoded!!.kind)
        assertEquals(CallId("call-9"), decoded.call.id)
        assertEquals(PrincipalId("courier-1"), decoded.call.caller)
        assertEquals("sess-caller", decoded.fromSessionId)
        assertEquals("sess-callee", decoded.targetSessionId)
        assertEquals("audio", decoded.iceCandidate?.sdpMid)
        assertEquals(1_797_936_040_000L, decoded.expiresAtEpochMillis)

        val answeredElsewhereBytes = ByteArrayOutputStream().apply {
            writeVarintField(this, 1, 8L)
            writeBytesField(this, 2, recordBytes)
            writeStringField(this, 3, "other-device")
        }.toByteArray()
        assertEquals(
            VoiceCallEventKind.ANSWERED_ELSEWHERE,
            codec.decodeCallEvent(answeredElsewhereBytes)?.kind,
        )

        assertNull(codec.decodeCallEvent(byteArrayOf(0x0A, 0x7F)))
        assertNull(codec.decodeCallCommandReply(byteArrayOf(0x12, 0x50)))
    }

    private fun buildCallRecordBytes(
        id: String,
        conversationId: String,
        orderNumber: String,
        caller: String,
        callee: String,
        state: Long,
        endReason: Long,
        startedAtMs: Long,
        clientCallId: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, id)
        writeStringField(out, 2, conversationId)
        writeStringField(out, 3, orderNumber)
        writeStringField(out, 4, caller)
        writeStringField(out, 5, callee)
        writeVarintField(out, 6, state)
        if (endReason != 0L) {
            writeVarintField(out, 7, endReason)
        }
        writeVarintField(out, 8, startedAtMs)
        writeStringField(out, 12, clientCallId)
        return out.toByteArray()
    }

    private fun parseTopLevelFields(
        bytes: ByteArray,
    ): Map<Int, ByteArray> {
        val map = linkedMapOf<Int, ByteArray>()
        var pos = 0
        while (pos < bytes.size) {
            val (tag, nextPos) = readVarint(bytes, pos)
            pos = nextPos
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            if (wireType == 2) {
                val (len, bodyStart) = readVarint(bytes, pos)
                val end = bodyStart + len.toInt()
                map[fieldNum] = bytes.copyOfRange(bodyStart, end)
                pos = end
            } else if (wireType == 0) {
                val (v, afterVal) = readVarint(bytes, pos)
                map[fieldNum] = v.toString().toByteArray(StandardCharsets.UTF_8)
                pos = afterVal
            } else {
                break
            }
        }
        return map
    }

    private fun readVarint(
        bytes: ByteArray,
        start: Int,
    ): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var idx = start
        while (idx < bytes.size) {
            val b = bytes[idx++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) {
                return result to idx
            }
            shift += 7
        }
        return result to idx
    }

    private fun writeStringField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: String,
    ) {
        writeBytesField(out, fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeBytesField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        bytes: ByteArray,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or 2L)
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun writeVarintField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: Long,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or 0L)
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
}
