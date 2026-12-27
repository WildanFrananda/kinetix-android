package com.kinetix.shop.dto.wallet

import kotlinx.serialization.Serializable

@Serializable
data class PaymentInstructionsDto(
    val bank: String? = null,
    val virtualAccountNumber: String? = null,
    val qrCodeUrl: String? = null,
    val expiresAt: String? = null,
)
