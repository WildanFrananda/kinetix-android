package com.kinetix.shop.models.wallet

data class TopUpInstructions(
    val bank: String?,
    val virtualAccountNumber: String?,
    val qrCodeUrl: String?,
    val expiresAt: String?,
)
