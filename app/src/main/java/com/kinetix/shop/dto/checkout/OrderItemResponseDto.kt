package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class OrderItemResponseDto(
    val id: String,
    val productId: String,
    val productTitle: String,
    val unitPrice: JsonPrimitive,
    val quantity: Int,
    val lineSubtotal: JsonPrimitive,
    val imageUrl: String? = null,
    val merchantStoreName: String? = null,
)
