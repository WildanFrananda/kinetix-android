package com.kinetix.shop.models.wallet

import com.kinetix.shop.models.ids.TopUpReference
import java.math.BigDecimal

data class TopUpRecord(
    val referenceNumber: TopUpReference,
    val status: TopUpStatus,
    val amount: BigDecimal,
    val adminFee: BigDecimal,
    val totalAmount: BigDecimal,
    val paymentMethod: TopUpPaymentMethod,
    val instructions: TopUpInstructions?,
)
