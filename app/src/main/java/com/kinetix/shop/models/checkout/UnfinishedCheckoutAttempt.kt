package com.kinetix.shop.models.checkout

import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.transaction.PendingTransactionState

data class UnfinishedCheckoutAttempt(
    val idempotencyKey: IdempotencyKey,
    val shippingAddress: String?,
    val recipientName: String?,
    val recipientPhone: String?,
    val shippingServiceTier: ShippingServiceTier?,
    val voucherCode: String?,
    val orderNumber: OrderNumber?,
    val state: PendingTransactionState,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
)
