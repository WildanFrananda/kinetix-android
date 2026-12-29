package com.kinetix.shop.models.chat

data class ChatRealtimeReceiptEvent(
    val receipt: ChatReadReceiptEvent,
) : ChatRealtimeEvent
