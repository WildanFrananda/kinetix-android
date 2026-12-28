package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class TopUpHistoryItemDto(
    val referenceNumber: String,
    val status: String,
    val amount: JsonPrimitive,
    val adminFee: JsonPrimitive,
    val totalAmount: JsonPrimitive,
    val paymentMethod: String,
    val bank: String? = null,
    val createdAt: String,
)
