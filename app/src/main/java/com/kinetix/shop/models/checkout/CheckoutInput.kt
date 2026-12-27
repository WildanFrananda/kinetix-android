package com.kinetix.shop.models.checkout

data class CheckoutInput(
    val shippingAddress: String,
    val recipientName: String,
    val recipientPhone: String,
    val shippingServiceTier: ShippingServiceTier? = null,
    val voucherCode: String? = null,
)
