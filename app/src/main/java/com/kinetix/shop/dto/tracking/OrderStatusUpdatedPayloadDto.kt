package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class OrderStatusUpdatedPayloadDto(
    val orderNumber: String? = null,
    val awbNumber: String? = null,
    val status: String? = null,
    val milestone: String? = null,
    val courierPrincipalId: String? = null,
    val assignedAt: String? = null,
    val deliveredAt: String? = null,
    val eventSequence: Long? = null,
)
