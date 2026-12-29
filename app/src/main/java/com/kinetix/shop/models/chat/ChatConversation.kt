package com.kinetix.shop.models.chat

import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId

data class ChatConversation(
    val id: ConversationId,
    val counterpart: PrincipalId,
    val orderNumber: OrderNumber?,
    val startedAtEpochMillis: Long,
    val unreadCount: Long,
    val lastReadMessageId: MessageId?,
    val counterpartOnline: Boolean,
)
