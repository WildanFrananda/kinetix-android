package com.kinetix.shop.services.chat

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.chat.ChatConnectionStatus

data class ChatStreamSnapshot(
    val connectionStatus: ChatConnectionStatus,
    val failure: Failure? = null,
)
