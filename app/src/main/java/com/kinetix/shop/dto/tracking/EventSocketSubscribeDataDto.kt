package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class EventSocketSubscribeDataDto(
    val orderId: String,
)
