package com.kinetix.shop.services.chat

import com.kinetix.shop.models.call.VoiceCallRealtimeCallReplyEvent
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatRealtimeMarkReadReplyEvent
import com.kinetix.shop.models.chat.ChatRealtimeSendReplyEvent
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationProtoCodecTest {
    private val codec = CommunicationProtoCodec()

    @Test
    fun encodesSendMessageAndMarkReadCommandsMatchingProto3WireTags() {
        val sendBytes = codec.encodeSendMessageCommand(
            clientMsgId = "c1",
            conversationId = ConversationId("v1"),
            body = "hi",
        )
        val expectedSend = byteArrayOf(
            0x0A, 0x02, 'c'.code.toByte(), '1'.code.toByte(),
            0x12, 0x02, 'v'.code.toByte(), '1'.code.toByte(),
            0x1A, 0x02, 'h'.code.toByte(), 'i'.code.toByte(),
        )
        assertArrayEquals(expectedSend, sendBytes)

        val readBytes = codec.encodeMarkReadCommand(
            clientReqId = "r1",
            conversationId = ConversationId("v1"),
            lastReadMessageId = MessageId("m9"),
        )
        val expectedRead = byteArrayOf(
            0x0A, 0x02, 'r'.code.toByte(), '1'.code.toByte(),
            0x12, 0x02, 'v'.code.toByte(), '1'.code.toByte(),
            0x1A, 0x02, 'm'.code.toByte(), '9'.code.toByte(),
        )
        assertArrayEquals(expectedRead, readBytes)
    }

    @Test
    fun decodesChatMessageAndReadReceiptWithOptionalUnreadPresence() {
        val msgBytes = buildProto {
            writeString(1, "msg-01")
            writeString(2, "conv-01")
            writeString(3, "merchant-1")
            writeString(4, "Paket siap dikirim")
            writeVarintField(5, 1_797_936_005_000L)
            writeString(6, "cli-01")
        }
        val decodedMsg = codec.decodeChatMessage(msgBytes)
        assertNotNull(decodedMsg)
        assertEquals(MessageId("msg-01"), decodedMsg!!.id)
        assertEquals(ConversationId("conv-01"), decodedMsg.conversationId)
        assertEquals(PrincipalId("merchant-1"), decodedMsg.sender)
        assertEquals("Paket siap dikirim", decodedMsg.body)
        assertEquals(1_797_936_005_000L, decodedMsg.sentAtEpochMillis)
        assertEquals("cli-01", decodedMsg.clientMsgId)

        val readStateBytes = buildProto {
            writeString(1, "conv-01")
            writeString(2, "buyer-1")
            writeString(3, "msg-01")
            writeVarintField(4, 1_797_936_010_000L)
        }
        val withZeroUnread = buildProto {
            writeBytes(1, readStateBytes)
            writeVarintField(2, 0L)
        }
        val decodedWithZero = codec.decodeReadReceiptEvent(withZeroUnread)
        assertNotNull(decodedWithZero)
        assertEquals(0L, decodedWithZero!!.readerUnreadCount)
        assertEquals(MessageId("msg-01"), decodedWithZero.readState.lastReadMessageId)

        val withoutUnread = buildProto {
            writeBytes(1, readStateBytes)
        }
        val decodedWithoutUnread = codec.decodeReadReceiptEvent(withoutUnread)
        assertNotNull(decodedWithoutUnread)
        assertNull(decodedWithoutUnread!!.readerUnreadCount)
    }

    @Test
    fun decodesCommandReplyVariantsAndRejectsTruncatedInput() {
        val embeddedMessage = buildProto {
            writeString(1, "msg-99")
            writeString(2, "conv-01")
            writeString(3, "buyer-1")
            writeString(4, "Hello")
            writeVarintField(5, 1_797_936_020_000L)
            writeString(6, "cli-99")
        }
        val sendReplySub = buildProto {
            writeVarintField(1, 1L)
            writeBytes(2, embeddedMessage)
            writeVarintField(4, 1L)
            writeVarintField(5, 1L)
        }
        val sendEnvelope = buildProto {
            writeString(1, "cli-99")
            writeBytes(2, sendReplySub)
        }
        val sendEvent = codec.decodeCommandReply(sendEnvelope) as? ChatRealtimeSendReplyEvent
        assertNotNull(sendEvent)
        assertEquals("cli-99", sendEvent!!.reply.correlationId)
        assertEquals(ChatCommandStatus.ACCEPTED, sendEvent.reply.status)
        assertTrue(sendEvent.reply.duplicate)
        assertTrue(sendEvent.reply.deliveredLive)
        assertEquals(MessageId("msg-99"), sendEvent.reply.message?.id)

        val markReadSub = buildProto {
            writeVarintField(1, 2L)
            writeString(5, "conversation_not_found")
        }
        val markReadEnvelope = buildProto {
            writeString(1, "req-5")
            writeBytes(3, markReadSub)
        }
        val readEvent = codec.decodeCommandReply(markReadEnvelope) as? ChatRealtimeMarkReadReplyEvent
        assertNotNull(readEvent)
        assertEquals("req-5", readEvent!!.reply.correlationId)
        assertEquals(ChatCommandStatus.REFUSED, readEvent.reply.status)
        assertEquals("conversation_not_found", readEvent.reply.errorCode)
        assertFalse(readEvent.reply.advanced)

        val callReplyOnly = buildProto {
            writeString(1, "call-req-1")
            writeBytes(4, byteArrayOf(0x08, 0x01))
        }
        val decodedCallReply = codec.decodeCommandReply(callReplyOnly) as? VoiceCallRealtimeCallReplyEvent
        assertNotNull(decodedCallReply)
        assertEquals("call-req-1", decodedCallReply!!.reply.correlationId)
        assertEquals(ChatCommandStatus.ACCEPTED, decodedCallReply.reply.status)

        val unknownReplyOnly = buildProto {
            writeString(1, "other-req-1")
            writeBytes(9, byteArrayOf(0x08, 0x01))
        }
        assertNull(codec.decodeCommandReply(unknownReplyOnly))

        assertNull(codec.decodeChatMessage(byteArrayOf(0x0A, 0x20, 0x41)))
    }

    private fun buildProto(
        block: ProtoTestBuilder.() -> Unit,
    ): ByteArray {
        val builder = ProtoTestBuilder()
        builder.block()
        return builder.toByteArray()
    }

    private class ProtoTestBuilder {
        private val out = ByteArrayOutputStream()

        fun writeVarintField(
            fieldNumber: Int,
            value: Long,
        ) {
            writeVarint((fieldNumber.toLong() shl 3) or 0L)
            writeVarint(value)
        }

        fun writeString(
            fieldNumber: Int,
            value: String,
        ) {
            writeBytes(fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
        }

        fun writeBytes(
            fieldNumber: Int,
            bytes: ByteArray,
        ) {
            writeVarint((fieldNumber.toLong() shl 3) or 2L)
            writeVarint(bytes.size.toLong())
            out.write(bytes)
        }

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun writeVarint(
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
}
