package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class EventSocketPingCommandDto(
    val event: String,
    val requestId: String,
    val schemaVersion: Int,
    val data: JsonObject = JsonObject(emptyMap()),
)
