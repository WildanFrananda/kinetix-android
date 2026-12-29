package com.kinetix.shop.models.chat

data class ChatSendMessageReply(
    val correlationId: String,
    val status: ChatCommandStatus,
    val message: ChatMessage?,
    val errorCode: String?,
    val duplicate: Boolean,
    val deliveredLive: Boolean,
)
