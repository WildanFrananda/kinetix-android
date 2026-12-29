package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenConversationRequestDto(
    @SerialName("counterpart")
    val counterpart: String,
    @SerialName("orderNumber")
    val orderNumber: String? = null,
)
