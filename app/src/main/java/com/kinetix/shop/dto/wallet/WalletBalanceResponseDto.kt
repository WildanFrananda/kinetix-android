package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class WalletBalanceResponseDto(
    val id: Long? = null,
    val ownerPrincipalId: String,
    val ownerType: String,
    val exists: Boolean,
    val availableBalance: JsonPrimitive,
    val heldOrPendingBalance: JsonPrimitive,
    val currency: String,
)
