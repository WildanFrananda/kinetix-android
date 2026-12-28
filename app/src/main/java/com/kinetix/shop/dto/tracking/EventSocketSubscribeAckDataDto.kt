package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class EventSocketSubscribeAckDataDto(
    val subscribed: Boolean? = null,
    val unsubscribed: Boolean? = null,
    val orderId: String? = null,
    val orderNumber: String? = null,
)
