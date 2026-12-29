package com.kinetix.shop.repositories.chat

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.chat.OpenConversationRequestDto
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.chat.ChatMessagePage
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.chat.ChatMqttClient
import com.kinetix.shop.services.chat.ChatStreamSnapshot
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import com.kinetix.shop.services.remote.CommunicationApiService
import com.kinetix.shop.services.session.SessionExecutionGateway
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@Singleton
class ChatRepositoryImpl @Inject constructor(
    private val communicationApiService: CommunicationApiService,
    private val chatMqttClient: ChatMqttClient,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val safeApiCaller: SafeApiCaller,
    private val errorClassifier: CommunicationErrorClassifier,
    private val chatMapper: ChatMapper,
) : ChatRepository {
    override val connectionStatus: StateFlow<ChatStreamSnapshot>
        get() = chatMqttClient.connectionStatus

    override val realtimeEvents: Flow<ChatRealtimeEvent>
        get() = chatMqttClient.events

    override fun acquireRealtimeConnection(): Flow<ChatStreamSnapshot> {
        return chatMqttClient.acquireConnection()
    }

    override suspend fun openConversation(
        counterpart: PrincipalId,
        orderNumber: OrderNumber?,
    ): Result<ChatConversation> {
        if (counterpart.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        val normalizedOrder = orderNumber?.value?.trim()?.takeIf { it.isNotEmpty() }
        val request = OpenConversationRequestDto(
            counterpart = counterpart.value.trim(),
            orderNumber = normalizedOrder,
        )
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.openConversation(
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
                    val mapped = chatMapper.toConversation(response.conversation)
                    if (mapped != null) {
                        Ok(mapped)
                    } else {
                        Err(UnreadableAnswerFailure())
                    }
                },
            )
        }
    }

    override suspend fun listConversations(
        limit: Int,
    ): Result<ImmutableList<ChatConversation>> {
        val clampedLimit = limit.coerceIn(1, NetworkPolicy.COMMUNICATION_MAX_PAGE_SIZE)
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.listConversations(
                        authorization = "Bearer ${session.accessToken}",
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
                    val mapped = mutableListOf<ChatConversation>()
                    for (item in response.conversations) {
                        val parsed = chatMapper.toConversation(item)
                            ?: return@execute Err(UnreadableAnswerFailure())
                        mapped.add(parsed)
                    }
                    Ok(mapped.toImmutableList())
                },
            )
        }
    }

    override suspend fun listMessages(
        conversationId: ConversationId,
        before: MessageId?,
        limit: Int,
    ): Result<ChatMessagePage> {
        if (conversationId.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        val clampedLimit = limit.coerceIn(1, NetworkPolicy.COMMUNICATION_MAX_PAGE_SIZE)
        val normalizedBefore = before?.value?.trim()?.takeIf { it.isNotEmpty() }
        return sessionExecutionGateway.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    communicationApiService.listMessages(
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
                    val mapped = mutableListOf<ChatMessage>()
                    for (item in response.messages) {
                        val parsed = chatMapper.toMessage(item)
                            ?: return@execute Err(UnreadableAnswerFailure())
                        mapped.add(parsed)
                    }
                    val nextCursor = if (mapped.isEmpty()) {
                        null
                    } else {
                        response.nextBefore?.trim()?.takeIf { it.isNotEmpty() }?.let(::MessageId)
                    }
                    Ok(
                        ChatMessagePage(
                            messages = mapped.toImmutableList(),
                            nextBefore = nextCursor,
                        )
                    )
                },
            )
        }
    }

    override suspend fun sendMessage(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ): Result<ChatSendMessageReply> {
        return chatMqttClient.sendMessage(
            conversationId = conversationId,
            body = body,
            clientMsgId = clientMsgId,
        )
    }

    override suspend fun markRead(
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
        clientReqId: String,
    ): Result<ChatMarkReadReply> {
        return chatMqttClient.markRead(
            conversationId = conversationId,
            lastReadMessageId = lastReadMessageId,
            clientReqId = clientReqId,
        )
    }
}
