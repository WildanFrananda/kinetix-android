package com.kinetix.shop.models.transaction

import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference

data class PendingTransactionRecord(
    val idempotencyKey: IdempotencyKey,
    val principalId: PrincipalId,
    val operationType: PendingTransactionOperationType,
    val requestBodyJson: String,
    val state: PendingTransactionState,
    val referenceNumber: TopUpReference?,
    val lastKnownStatus: String?,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
)
