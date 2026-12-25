package com.kinetix.shop.models.wallet

data class CreateTopUpInput(
    val amountRupiah: Long,
    val paymentMethod: TopUpPaymentMethod,
    val bank: VirtualAccountBank?,
)
