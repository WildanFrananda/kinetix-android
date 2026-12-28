package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable

@Serializable
data class CheckoutQuoteRequestDto(
    val shippingAddress: String,
    val shippingServiceTier: String? = null,
    val voucherCode: String? = null,
)
