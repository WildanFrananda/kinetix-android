package com.kinetix.shop.models.chat

data class ChatRealtimeMarkReadReplyEvent(
    val reply: ChatMarkReadReply,
) : ChatRealtimeEvent
