package com.kinetix.shop.models.chat

data class ChatReadReceiptEvent(
    val readState: ChatReadState,
    val readerUnreadCount: Long?,
)
