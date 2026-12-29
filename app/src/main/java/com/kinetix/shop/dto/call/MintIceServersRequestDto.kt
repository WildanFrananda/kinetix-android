package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MintIceServersRequestDto(
    @SerialName("conversationId")
    val conversationId: String,
    @SerialName("callId")
    val callId: String? = null,
)
