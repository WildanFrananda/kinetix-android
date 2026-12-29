package com.kinetix.shop.models.chat

data class ChatRealtimeMessageEvent(
    val message: ChatMessage,
) : ChatRealtimeEvent
