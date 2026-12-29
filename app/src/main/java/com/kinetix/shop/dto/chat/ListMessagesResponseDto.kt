package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListMessagesResponseDto(
    @SerialName("messages")
    val messages: List<ChatMessageDto> = emptyList(),
    @SerialName("nextBefore")
    val nextBefore: String? = null,
)
