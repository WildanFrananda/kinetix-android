package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class EventSocketInboundEnvelopeDto(
    val event: String,
    val eventId: String? = null,
    val requestId: String? = null,
    val schemaVersion: Int? = null,
    val orderId: String? = null,
    val sequence: Long? = null,
    val occurredAt: String? = null,
    val sentAt: String? = null,
    val data: JsonObject? = null,
    val error: EventSocketErrorDetailDto? = null,
)
