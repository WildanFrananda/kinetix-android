package com.kinetix.shop.models.chat

data class ChatMarkReadReply(
    val correlationId: String,
    val status: ChatCommandStatus,
    val readState: ChatReadState?,
    val unreadCount: Long,
    val advanced: Boolean,
    val errorCode: String?,
)
