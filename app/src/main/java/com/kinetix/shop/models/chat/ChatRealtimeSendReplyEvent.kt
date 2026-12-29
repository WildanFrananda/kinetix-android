package com.kinetix.shop.models.chat

data class ChatRealtimeSendReplyEvent(
    val reply: ChatSendMessageReply,
) : ChatRealtimeEvent
