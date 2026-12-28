package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class EventSocketSubscribeCommandDto(
    val event: String,
    val requestId: String,
    val schemaVersion: Int,
    val data: EventSocketSubscribeDataDto,
)
