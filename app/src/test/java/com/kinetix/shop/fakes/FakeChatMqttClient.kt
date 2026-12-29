package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.services.chat.ChatMqttClient
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

class FakeChatMqttClient : ChatMqttClient {
    val statusState = MutableStateFlow(
        ChatStreamSnapshot(connectionStatus = ChatConnectionStatus.LIVE),
    )
    val eventFlow = MutableSharedFlow<ChatRealtimeEvent>(extraBufferCapacity = 32)
    var activeAcquisitions: Int = 0
    val sentMessages = mutableListOf<Triple<ConversationId, String, String>>()
    val markedReads = mutableListOf<Triple<ConversationId, MessageId, String>>()
    val sentCallCommands = mutableListOf<Pair<ByteArray, String>>()
    var sendResponder: (ConversationId, String, String) -> Result<ChatSendMessageReply> =
        { _, _, clientMsgId ->
            Ok(
                ChatSendMessageReply(
                    correlationId = clientMsgId,
                    status = ChatCommandStatus.ACCEPTED,
                    message = null,
                    errorCode = null,
                    duplicate = false,
                    deliveredLive = true,
                )
            )
        }
    var markReadResponder: (ConversationId, MessageId, String) -> Result<ChatMarkReadReply> =
        { _, _, clientReqId ->
            Ok(
                ChatMarkReadReply(
                    correlationId = clientReqId,
                    status = ChatCommandStatus.ACCEPTED,
                    readState = null,
                    unreadCount = 0L,
                    advanced = true,
                    errorCode = null,
                )
            )
        }
    var sendCallCommandResponder: (ByteArray, String) -> Result<VoiceCallCommandReply> =
        { _, clientReqId ->
            Ok(
                VoiceCallCommandReply(
                    correlationId = clientReqId,
                    status = ChatCommandStatus.ACCEPTED,
                    call = null,
                    errorCode = null,
                    duplicate = false,
                    iceConfig = null,
                )
            )
        }

    override val connectionStatus: StateFlow<ChatStreamSnapshot> = statusState.asStateFlow()

    override val events: Flow<ChatRealtimeEvent> = eventFlow.asSharedFlow()

    override fun acquireConnection(): Flow<ChatStreamSnapshot> = flow {
        activeAcquisitions += 1
        try {
            statusState.collect { emit(it) }
        } finally {
            activeAcquisitions -= 1
        }
    }

    override suspend fun sendMessage(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ): Result<ChatSendMessageReply> {
        sentMessages.add(Triple(conversationId, body, clientMsgId))
        return sendResponder(conversationId, body, clientMsgId)
    }

    override suspend fun markRead(
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
        clientReqId: String,
    ): Result<ChatMarkReadReply> {
        markedReads.add(Triple(conversationId, lastReadMessageId, clientReqId))
        return markReadResponder(conversationId, lastReadMessageId, clientReqId)
    }

    override suspend fun sendCallCommand(
        payload: ByteArray,
        clientReqId: String,
    ): Result<VoiceCallCommandReply> {
        sentCallCommands.add(payload to clientReqId)
        return sendCallCommandResponder(payload, clientReqId)
    }
}
