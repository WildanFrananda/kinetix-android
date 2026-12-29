package com.kinetix.shop.services.chat

import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallRealtimeCallReplyEvent
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.chat.ChatReadReceiptEvent
import com.kinetix.shop.models.chat.ChatReadState
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatRealtimeMarkReadReplyEvent
import com.kinetix.shop.models.chat.ChatRealtimeSendReplyEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.call.CommunicationCallProtoCodec
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommunicationProtoCodec @Inject constructor(
    private val callProtoCodec: CommunicationCallProtoCodec,
) {
    constructor() : this(CommunicationCallProtoCodec())
    fun encodeSendMessageCommand(
        clientMsgId: String,
        conversationId: ConversationId,
        body: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, clientMsgId)
        writeStringField(out, 2, conversationId.value)
        writeStringField(out, 3, body)
        return out.toByteArray()
    }

    fun encodeMarkReadCommand(
        clientReqId: String,
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, clientReqId)
        writeStringField(out, 2, conversationId.value)
        writeStringField(out, 3, lastReadMessageId.value)
        return out.toByteArray()
    }

    fun decodeChatMessage(
        bytes: ByteArray,
    ): ChatMessage? {
        val cursor = ProtoCursor(bytes, 0, bytes.size)
        return readChatMessage(cursor)
    }

    fun decodeReadReceiptEvent(
        bytes: ByteArray,
    ): ChatReadReceiptEvent? {
        val cursor = ProtoCursor(bytes, 0, bytes.size)
        var readState: ChatReadState? = null
        var hasReaderUnreadCount = false
        var readerUnreadCount = 0L

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) {
                        return null
                    }
                    val sub = cursor.readSubCursor() ?: return null
                    readState = readReadState(sub) ?: return null
                }
                2 -> {
                    if (wireType != WIRE_VARINT) {
                        return null
                    }
                    readerUnreadCount = cursor.readVarint() ?: return null
                    hasReaderUnreadCount = true
                }
                else -> {
                    if (!cursor.skipField(wireType)) {
                        return null
                    }
                }
            }
        }

        val resolvedState = readState ?: return null
        return ChatReadReceiptEvent(
            readState = resolvedState,
            readerUnreadCount = if (hasReaderUnreadCount) readerUnreadCount else null,
        )
    }

    fun decodeCommandReply(
        bytes: ByteArray,
    ): ChatRealtimeEvent? {
        val cursor = ProtoCursor(bytes, 0, bytes.size)
        var correlationId = ""
        var sendReply: ChatSendMessageReply? = null
        var markReadReply: ChatMarkReadReply? = null
        var callReply: VoiceCallCommandReply? = null

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) {
                        return null
                    }
                    correlationId = cursor.readString() ?: return null
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) {
                        return null
                    }
                    val sub = cursor.readSubCursor() ?: return null
                    sendReply = readSendMessageReply(sub) ?: return null
                    markReadReply = null
                    callReply = null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) {
                        return null
                    }
                    val sub = cursor.readSubCursor() ?: return null
                    markReadReply = readMarkReadReply(sub) ?: return null
                    sendReply = null
                    callReply = null
                }
                4 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) {
                        return null
                    }
                    val subBytes = cursor.readBytes() ?: return null
                    callReply = callProtoCodec.decodeCallCommandReply(subBytes) ?: return null
                    sendReply = null
                    markReadReply = null
                }
                else -> {
                    if (!cursor.skipField(wireType)) {
                        return null
                    }
                }
            }
        }

        val resolvedSend = sendReply
        if (resolvedSend != null) {
            return ChatRealtimeSendReplyEvent(
                reply = resolvedSend.copy(correlationId = correlationId),
            )
        }
        val resolvedMarkRead = markReadReply
        if (resolvedMarkRead != null) {
            return ChatRealtimeMarkReadReplyEvent(
                reply = resolvedMarkRead.copy(correlationId = correlationId),
            )
        }
        val resolvedCall = callReply
        if (resolvedCall != null) {
            return VoiceCallRealtimeCallReplyEvent(
                reply = resolvedCall.copy(correlationId = correlationId),
            )
        }
        return null
    }

    private fun readChatMessage(
        cursor: ProtoCursor,
    ): ChatMessage? {
        var id = ""
        var conversationId = ""
        var sender = ""
        var body = ""
        var sentAtMs = 0L
        var clientMsgId = ""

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
                    sender = cursor.readString() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    body = cursor.readString() ?: return null
                }
                5 -> {
                    if (wireType != WIRE_VARINT) return null
                    sentAtMs = cursor.readVarint() ?: return null
                }
                6 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    clientMsgId = cursor.readString() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        if (id.isBlank() || conversationId.isBlank() || sender.isBlank()) {
            return null
        }

        return ChatMessage(
            id = MessageId(id),
            conversationId = ConversationId(conversationId),
            sender = PrincipalId(sender),
            body = body,
            sentAtEpochMillis = sentAtMs,
            clientMsgId = clientMsgId,
        )
    }

    private fun readReadState(
        cursor: ProtoCursor,
    ): ChatReadState? {
        var conversationId = ""
        var reader = ""
        var lastReadMessageId = ""
        var updatedAtMs = 0L

        while (cursor.hasRemaining()) {
            val tag = cursor.readVarint() ?: return null
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    conversationId = cursor.readString() ?: return null
                }
                2 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    reader = cursor.readString() ?: return null
                }
                3 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    lastReadMessageId = cursor.readString() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_VARINT) return null
                    updatedAtMs = cursor.readVarint() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        if (conversationId.isBlank() || reader.isBlank() || lastReadMessageId.isBlank()) {
            return null
        }

        return ChatReadState(
            conversationId = ConversationId(conversationId),
            reader = PrincipalId(reader),
            lastReadMessageId = MessageId(lastReadMessageId),
            updatedAtEpochMillis = updatedAtMs,
        )
    }

    private fun readSendMessageReply(
        cursor: ProtoCursor,
    ): ChatSendMessageReply? {
        var status = ChatCommandStatus.UNSPECIFIED
        var message: ChatMessage? = null
        var error = ""
        var duplicate = false
        var deliveredLive = false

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
                    message = readChatMessage(sub) ?: return null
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
                    if (wireType != WIRE_VARINT) return null
                    deliveredLive = (cursor.readVarint() ?: return null) != 0L
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        return ChatSendMessageReply(
            correlationId = "",
            status = status,
            message = message,
            errorCode = error.takeIf { it.isNotBlank() },
            duplicate = duplicate,
            deliveredLive = deliveredLive,
        )
    }

    private fun readMarkReadReply(
        cursor: ProtoCursor,
    ): ChatMarkReadReply? {
        var status = ChatCommandStatus.UNSPECIFIED
        var readState: ChatReadState? = null
        var unreadCount = 0L
        var advanced = false
        var error = ""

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
                    readState = readReadState(sub) ?: return null
                }
                3 -> {
                    if (wireType != WIRE_VARINT) return null
                    unreadCount = cursor.readVarint() ?: return null
                }
                4 -> {
                    if (wireType != WIRE_VARINT) return null
                    advanced = (cursor.readVarint() ?: return null) != 0L
                }
                5 -> {
                    if (wireType != WIRE_LENGTH_DELIMITED) return null
                    error = cursor.readString() ?: return null
                }
                else -> {
                    if (!cursor.skipField(wireType)) return null
                }
            }
        }

        return ChatMarkReadReply(
            correlationId = "",
            status = status,
            readState = readState,
            unreadCount = unreadCount,
            advanced = advanced,
            errorCode = error.takeIf { it.isNotBlank() },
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

    private fun writeStringField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: String,
    ) {
        if (value.isEmpty()) {
            return
        }
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeVarint(out, ((fieldNumber.toLong()) shl 3) or WIRE_LENGTH_DELIMITED.toLong())
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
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

        fun readBytes(): ByteArray? {
            val lengthLong = readVarint() ?: return null
            if (lengthLong < 0L || lengthLong > (limit - pos).toLong()) {
                return null
            }
            val length = lengthLong.toInt()
            val copy = bytes.copyOfRange(pos, pos + length)
            pos += length
            return copy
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
