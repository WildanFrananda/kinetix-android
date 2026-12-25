package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class TopUpPolicyResponseDto(
    val currency: String,
    val maximumAmount: JsonPrimitive,
    val maximumWalletBalance: JsonPrimitive,
    val maximumPendingCount: Int,
    val activePendingCount: Long,
    val activePendingReferenceNumber: String? = null,
    val methods: Map<String, TopUpMethodPolicyDto>,
)
