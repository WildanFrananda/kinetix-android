package com.kinetix.shop.models.checkout

import java.math.BigDecimal

data class ShippingTierQuote(
    val serviceTier: ShippingServiceTier,
    val serviceName: String?,
    val estimatedDeliveryTime: String?,
    val distanceKm: Double?,
    val isAvailable: Boolean,
    val unavailableReason: String?,
    val baseShippingFee: BigDecimal?,
    val estimatedFinalTotal: BigDecimal?,
)
