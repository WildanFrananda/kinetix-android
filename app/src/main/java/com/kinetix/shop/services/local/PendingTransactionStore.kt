package com.kinetix.shop.services.local

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionRecord
import com.kinetix.shop.models.transaction.PendingTransactionState

interface PendingTransactionStore {
    suspend fun createAttempt(
        idempotencyKey: IdempotencyKey,
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        requestBodyJson: String,
    ): Result<PendingTransactionRecord>

    suspend fun findByKey(
        idempotencyKey: IdempotencyKey,
    ): Result<PendingTransactionRecord?>

    suspend fun listByPrincipal(
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        includeConcluded: Boolean = false,
    ): Result<List<PendingTransactionRecord>>

    suspend fun updateOutcome(
        idempotencyKey: IdempotencyKey,
        state: PendingTransactionState,
        referenceNumber: TopUpReference?,
        lastKnownStatus: String?,
    ): Result<UnitSentinel>

    suspend fun remove(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel>
}
