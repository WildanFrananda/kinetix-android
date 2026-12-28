package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class CheckoutQuoteResponseDto(
    val merchantPrincipalId: String? = null,
    val merchantStoreName: String? = null,
    val subtotal: JsonPrimitive,
    val discountAmount: JsonPrimitive,
    val appliedVoucher: String? = null,
    val selectedServiceTier: String,
    val baseShippingFee: JsonPrimitive,
    val shippingDiscount: JsonPrimitive,
    val finalShippingFee: JsonPrimitive,
    val finalTotal: JsonPrimitive,
    val distanceKm: Double = 0.0,
    val parcelWeightGrams: Int = 0,
    val tiers: List<ShippingTierQuoteDto> = emptyList(),
)
