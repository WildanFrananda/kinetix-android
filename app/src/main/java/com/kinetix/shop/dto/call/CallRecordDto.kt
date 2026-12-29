package com.kinetix.shop.dto.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class CallRecordDto(
    @SerialName("id")
    val id: String,
    @SerialName("conversationId")
    val conversationId: String,
    @SerialName("orderNumber")
    val orderNumber: String,
    @SerialName("caller")
    val caller: String,
    @SerialName("callee")
    val callee: String,
    @SerialName("state")
    val state: String = "CALL_STATE_UNSPECIFIED",
    @SerialName("endReason")
    val endReason: String = "CALL_END_REASON_UNSPECIFIED",
    @SerialName("startedAtMs")
    val startedAtMs: JsonPrimitive? = null,
    @SerialName("answeredAtMs")
    val answeredAtMs: JsonPrimitive? = null,
    @SerialName("endedAtMs")
    val endedAtMs: JsonPrimitive? = null,
    @SerialName("durationSeconds")
    val durationSeconds: Int = 0,
    @SerialName("clientCallId")
    val clientCallId: String = "",
)
