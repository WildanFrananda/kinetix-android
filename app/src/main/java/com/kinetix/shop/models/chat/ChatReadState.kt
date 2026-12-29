package com.kinetix.shop.models.chat

import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId

data class ChatReadState(
    val conversationId: ConversationId,
    val reader: PrincipalId,
    val lastReadMessageId: MessageId,
    val updatedAtEpochMillis: Long,
)
