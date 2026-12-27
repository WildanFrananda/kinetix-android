package com.kinetix.shop.models.checkout

enum class OrderStatus(
    val wireName: String,
) {
    PENDING_PAYMENT("PENDING_PAYMENT"),
    PAID("PAID"),
    PROCESSING_FULFILLMENT("PROCESSING_FULFILLMENT"),
    SHIPPED("SHIPPED"),
    DELIVERED("DELIVERED"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED"),
    REFUNDED("REFUNDED"),
    UNKNOWN("UNKNOWN");

    companion object {
        fun fromWire(
            raw: String?,
        ): OrderStatus {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.wireName == normalized } ?: UNKNOWN
        }
    }
}
