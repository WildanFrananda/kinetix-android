package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class ChatMessageDto(
    @SerialName("id")
    val id: String,
    @SerialName("conversationId")
    val conversationId: String,
    @SerialName("sender")
    val sender: String,
    @SerialName("body")
    val body: String,
    @SerialName("sentAtMs")
    val sentAtMs: JsonPrimitive? = null,
    @SerialName("clientMsgId")
    val clientMsgId: String = "",
)
