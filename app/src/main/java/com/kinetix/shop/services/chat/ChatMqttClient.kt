package com.kinetix.shop.services.chat

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ChatMqttClient {
    val connectionStatus: StateFlow<ChatStreamSnapshot>

    val events: Flow<ChatRealtimeEvent>

    fun acquireConnection(): Flow<ChatStreamSnapshot>

    suspend fun sendMessage(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ): Result<ChatSendMessageReply>

    suspend fun markRead(
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
        clientReqId: String,
    ): Result<ChatMarkReadReply>

    suspend fun sendCallCommand(
        payload: ByteArray,
        clientReqId: String,
    ): Result<VoiceCallCommandReply>
}
