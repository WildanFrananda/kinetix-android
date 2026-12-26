package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class OrderResponseDto(
    val id: String,
    val orderNumber: String,
    val customerPrincipalId: String,
    val merchantPrincipalId: String,
    val driverPrincipalId: String? = null,
    val status: String,
    val subtotal: JsonPrimitive,
    val discountAmount: JsonPrimitive,
    val appliedVoucher: String? = null,
    val finalTotal: JsonPrimitive,
    val shippingAddress: String,
    val shippingServiceTier: String,
    val baseShippingFee: JsonPrimitive,
    val shippingDiscount: JsonPrimitive,
    val finalShippingFee: JsonPrimitive,
    val distanceKm: Double,
    val shippingQuoteBasis: String,
    val createdAt: String,
    val items: List<OrderItemResponseDto> = emptyList(),
)
