package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class ShippingTierQuoteDto(
    val serviceTier: String,
    val serviceName: String? = null,
    val estimatedDeliveryTime: String? = null,
    val distanceKm: Double? = null,
    val isAvailable: Boolean = true,
    val unavailableReason: String? = null,
    val baseShippingFee: JsonPrimitive? = null,
    val estimatedFinalTotal: JsonPrimitive? = null,
)
