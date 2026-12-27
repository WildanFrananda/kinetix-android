package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable

@Serializable
data class CheckoutRequestDto(
    val shippingAddress: String,
    val recipientName: String,
    val recipientPhone: String,
    val shippingServiceTier: String? = null,
    val voucherCode: String? = null,
)
