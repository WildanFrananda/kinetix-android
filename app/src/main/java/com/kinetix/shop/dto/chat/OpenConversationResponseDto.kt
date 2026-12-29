package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenConversationResponseDto(
    @SerialName("conversation")
    val conversation: ConversationSummaryDto,
)
