package com.kinetix.shop.models.tracking

enum class OrderDeliveryMilestone {
    PENDING_COURIER,
    COURIER_ASSIGNED,
    PICKED_UP,
    DELIVERED,
    CANCELLED,
    UNKNOWN;

    val isTerminal: Boolean
        get() = this == DELIVERED || this == CANCELLED

    companion object {
        fun fromWire(
            raw: String?,
        ): OrderDeliveryMilestone {
            return when (raw?.trim()?.uppercase()) {
                "PENDING_COURIER", "PENDING" -> PENDING_COURIER
                "COURIER_ASSIGNED", "ASSIGNED" -> COURIER_ASSIGNED
                "PICKED_UP", "IN_TRANSIT" -> PICKED_UP
                "DELIVERED", "COMPLETED" -> DELIVERED
                "CANCELLED", "CANCELED" -> CANCELLED
                else -> UNKNOWN
            }
        }
    }
}
