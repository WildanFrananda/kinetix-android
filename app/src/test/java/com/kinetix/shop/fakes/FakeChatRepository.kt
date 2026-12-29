package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatMessagePage
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.repositories.chat.ChatRepository
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

class FakeChatRepository : ChatRepository {
    val statusState = MutableStateFlow(
        ChatStreamSnapshot(connectionStatus = ChatConnectionStatus.LIVE),
    )
    val eventFlow = MutableSharedFlow<ChatRealtimeEvent>(extraBufferCapacity = 32)
    var activeAcquisitions: Int = 0

    var openResponder: (PrincipalId, OrderNumber?) -> Result<ChatConversation> =
        { counterpart, orderNumber ->
            Ok(
                ChatConversation(
                    id = ConversationId("conv-1"),
                    counterpart = counterpart,
                    orderNumber = orderNumber,
                    startedAtEpochMillis = 1_797_936_000_000L,
                    unreadCount = 0L,
                    lastReadMessageId = null,
                    counterpartOnline = true,
                )
            )
        }
    var listConversationsResponder: (Int) -> Result<ImmutableList<ChatConversation>> =
        { Ok(persistentListOf()) }
    var listMessagesResponder: (ConversationId, MessageId?, Int) -> Result<ChatMessagePage> =
        { _, _, _ -> Ok(ChatMessagePage(persistentListOf(), null)) }
    var sendMessageResponder: (ConversationId, String, String) -> Result<ChatSendMessageReply> =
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

    val openedCalls = mutableListOf<Pair<PrincipalId, OrderNumber?>>()
    val sentCalls = mutableListOf<Triple<ConversationId, String, String>>()
    val markReadCalls = mutableListOf<Triple<ConversationId, MessageId, String>>()

    override val connectionStatus: StateFlow<ChatStreamSnapshot> = statusState.asStateFlow()

    override val realtimeEvents: Flow<ChatRealtimeEvent> = eventFlow.asSharedFlow()

    override fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot> = flow {
        activeAcquisitions += 1
        try {
            statusState.collect { emit(it) }
        } finally {
            activeAcquisitions -= 1
        }
    }

    override suspend fun openConversation(
        counterpart: PrincipalId,
        orderNumber: OrderNumber?,
    ): Result<ChatConversation> {
        openedCalls.add(counterpart to orderNumber)
        return openResponder(counterpart, orderNumber)
    }

    override suspend fun listConversations(
        limit: Int,
    ): Result<ImmutableList<ChatConversation>> {
        return listConversationsResponder(limit)
    }

    override suspend fun listMessages(
        conversationId: ConversationId,
        before: MessageId?,
        limit: Int,
    ): Result<ChatMessagePage> {
        return listMessagesResponder(conversationId, before, limit)
    }

    override suspend fun sendMessage(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ): Result<ChatSendMessageReply> {
        sentCalls.add(Triple(conversationId, body, clientMsgId))
        return sendMessageResponder(conversationId, body, clientMsgId)
    }

    override suspend fun markRead(
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
        clientReqId: String,
    ): Result<ChatMarkReadReply> {
        markReadCalls.add(Triple(conversationId, lastReadMessageId, clientReqId))
        return markReadResponder(conversationId, lastReadMessageId, clientReqId)
    }
}
