package com.kinetix.shop.models.chat

import com.kinetix.shop.models.ids.MessageId
import kotlinx.collections.immutable.ImmutableList

data class ChatMessagePage(
    val messages: ImmutableList<ChatMessage>,
    val nextBefore: MessageId?,
)
