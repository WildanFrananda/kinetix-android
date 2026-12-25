package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionRecord
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.services.local.PendingTransactionStore

class FakePendingTransactionStore : PendingTransactionStore {
    val records = linkedMapOf<String, PendingTransactionRecord>()
    var forcedFailure: Failure? = null
    var nowEpochSeconds: Long = 1_700_000_000L

    override suspend fun createAttempt(
        idempotencyKey: IdempotencyKey,
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        requestBodyJson: String,
    ): Result<PendingTransactionRecord> {
        forcedFailure?.let { return Err(it) }
        val record = PendingTransactionRecord(
            idempotencyKey = idempotencyKey,
            principalId = principalId,
            operationType = operationType,
            requestBodyJson = requestBodyJson,
            state = PendingTransactionState.SUBMITTING,
            referenceNumber = null,
            lastKnownStatus = null,
            createdAtEpochSeconds = nowEpochSeconds,
            updatedAtEpochSeconds = nowEpochSeconds,
        )
        records[idempotencyKey.value] = record
        return Ok(record)
    }

    override suspend fun findByKey(
        idempotencyKey: IdempotencyKey,
    ): Result<PendingTransactionRecord?> {
        forcedFailure?.let { return Err(it) }
        return Ok(records[idempotencyKey.value])
    }

    override suspend fun listByPrincipal(
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
        includeConcluded: Boolean,
    ): Result<List<PendingTransactionRecord>> {
        forcedFailure?.let { return Err(it) }
        val filtered = records.values
            .filter { it.principalId == principalId && it.operationType == operationType }
            .filter { includeConcluded || it.state != PendingTransactionState.CONCLUDED }
            .sortedByDescending { it.createdAtEpochSeconds }
        return Ok(filtered)
    }

    override suspend fun updateOutcome(
        idempotencyKey: IdempotencyKey,
        state: PendingTransactionState,
        referenceNumber: TopUpReference?,
        lastKnownStatus: String?,
    ): Result<UnitSentinel> {
        forcedFailure?.let { return Err(it) }
        val existing = records[idempotencyKey.value] ?: return Ok(UnitSentinel)
        records[idempotencyKey.value] = existing.copy(
            state = state,
            referenceNumber = referenceNumber,
            lastKnownStatus = lastKnownStatus,
            updatedAtEpochSeconds = nowEpochSeconds + 1L,
        )
        return Ok(UnitSentinel)
    }

    override suspend fun remove(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        forcedFailure?.let { return Err(it) }
        records.remove(idempotencyKey.value)
        return Ok(UnitSentinel)
    }
}
