package com.kinetix.shop.repositories.chat

import com.kinetix.shop.dto.chat.ChatMessageDto
import com.kinetix.shop.dto.chat.ConversationSummaryDto
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonPrimitive

@Singleton
class ChatMapper @Inject constructor() {
    fun toConversation(
        dto: ConversationSummaryDto,
    ): ChatConversation? {
        if (dto.id.isBlank() || dto.counterpart.isBlank()) {
            return null
        }
        val startedAtMs = parseProtoInt64(dto.startedAtMs) ?: 0L
        val unreadCount = (parseProtoInt64(dto.unreadCount) ?: 0L).coerceAtLeast(0L)
        return ChatConversation(
            id = ConversationId(dto.id),
            counterpart = PrincipalId(dto.counterpart),
            orderNumber = dto.orderNumber?.takeIf { it.isNotBlank() }?.let(::OrderNumber),
            startedAtEpochMillis = startedAtMs,
            unreadCount = unreadCount,
            lastReadMessageId = dto.lastReadMessageId?.takeIf { it.isNotBlank() }?.let(::MessageId),
            counterpartOnline = dto.counterpartOnline,
        )
    }

    fun toMessage(
        dto: ChatMessageDto,
    ): ChatMessage? {
        if (dto.id.isBlank() || dto.conversationId.isBlank() || dto.sender.isBlank()) {
            return null
        }
        val sentAtMs = parseProtoInt64(dto.sentAtMs) ?: 0L
        return ChatMessage(
            id = MessageId(dto.id),
            conversationId = ConversationId(dto.conversationId),
            sender = PrincipalId(dto.sender),
            body = dto.body,
            sentAtEpochMillis = sentAtMs,
            clientMsgId = dto.clientMsgId,
        )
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
