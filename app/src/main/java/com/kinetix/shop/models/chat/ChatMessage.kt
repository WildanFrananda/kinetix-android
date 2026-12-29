package com.kinetix.shop.models.chat

import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId

data class ChatMessage(
    val id: MessageId,
    val conversationId: ConversationId,
    val sender: PrincipalId,
    val body: String,
    val sentAtEpochMillis: Long,
    val clientMsgId: String,
)
