package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable

@Serializable
data class TopUpRequestDto(
    val amount: Long,
    val paymentMethod: String,
    val bank: String? = null,
)
