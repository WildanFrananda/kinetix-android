package com.kinetix.shop.models.tracking

import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId

data class OrderStatusUpdateEvent(
    val eventId: String,
    val orderNumber: OrderNumber,
    val awbNumber: String?,
    val milestone: OrderDeliveryMilestone,
    val courierPrincipalId: PrincipalId?,
    val assignedAt: String?,
    val deliveredAt: String?,
    val occurredAt: String?,
    val sequence: Long?,
)
