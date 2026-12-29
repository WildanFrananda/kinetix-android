package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ListConversationsResponseDto(
    @SerialName("conversations")
    val conversations: List<ConversationSummaryDto> = emptyList(),
)
