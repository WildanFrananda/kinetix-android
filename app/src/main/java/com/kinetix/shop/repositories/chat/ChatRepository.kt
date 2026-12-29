package com.kinetix.shop.repositories.chat

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatMessagePage
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ChatRepository {
    val connectionStatus: StateFlow<ChatStreamSnapshot>

    val realtimeEvents: Flow<ChatRealtimeEvent>

    fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot>

    suspend fun openConversation(
        counterpart: PrincipalId,
        orderNumber: OrderNumber? = null,
    ): Result<ChatConversation>

    suspend fun listConversations(
        limit: Int = NetworkPolicy.COMMUNICATION_DEFAULT_PAGE_SIZE,
    ): Result<ImmutableList<ChatConversation>>

    suspend fun listMessages(
        conversationId: ConversationId,
        before: MessageId? = null,
        limit: Int = NetworkPolicy.COMMUNICATION_DEFAULT_PAGE_SIZE,
    ): Result<ChatMessagePage>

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
}
