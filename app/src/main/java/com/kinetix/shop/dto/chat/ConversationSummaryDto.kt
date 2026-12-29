package com.kinetix.shop.dto.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class ConversationSummaryDto(
    @SerialName("id")
    val id: String,
    @SerialName("counterpart")
    val counterpart: String,
    @SerialName("orderNumber")
    val orderNumber: String? = null,
    @SerialName("startedAtMs")
    val startedAtMs: JsonPrimitive? = null,
    @SerialName("unreadCount")
    val unreadCount: JsonPrimitive? = null,
    @SerialName("lastReadMessageId")
    val lastReadMessageId: String? = null,
    @SerialName("counterpartOnline")
    val counterpartOnline: Boolean = false,
)
