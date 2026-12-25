package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class TopUpMethodPolicyDto(
    val minimumAmount: JsonPrimitive,
    val adminFeeType: String,
    val adminFeeAmount: JsonPrimitive,
    val adminFeeBps: Int,
    val expiryMinutes: Int,
    val supportedBanks: List<String> = emptyList(),
)
