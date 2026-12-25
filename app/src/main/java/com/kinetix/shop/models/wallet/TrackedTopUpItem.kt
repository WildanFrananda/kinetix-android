package com.kinetix.shop.models.wallet

import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionState

data class TrackedTopUpItem(
    val idempotencyKey: IdempotencyKey?,
    val state: PendingTransactionState,
    val requestedAmountRupiah: Long?,
    val requestedPaymentMethod: TopUpPaymentMethod,
    val requestedBank: VirtualAccountBank?,
    val referenceNumber: TopUpReference?,
    val status: TopUpStatus?,
    val liveRecord: TopUpRecord?,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
) {
    val trackingKey: String
        get() = idempotencyKey?.value
            ?: referenceNumber?.value
            ?: "topup_$createdAtEpochSeconds"

    val needsUserResolution: Boolean
        get() = idempotencyKey != null &&
            (state == PendingTransactionState.SUBMITTING || state == PendingTransactionState.UNKNOWN_OUTCOME)

    val isAwaitingSettlement: Boolean
        get() = state == PendingTransactionState.AWAITING_SETTLEMENT &&
            (liveRecord?.status ?: status ?: TopUpStatus.PENDING).shouldPoll
}
