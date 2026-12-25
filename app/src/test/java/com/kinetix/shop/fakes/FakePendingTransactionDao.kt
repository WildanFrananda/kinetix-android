package com.kinetix.shop.fakes

import com.kinetix.shop.services.local.PendingTransactionDao
import com.kinetix.shop.services.local.PendingTransactionEntity

class FakePendingTransactionDao : PendingTransactionDao {
    private val rows = linkedMapOf<String, PendingTransactionEntity>()
    var failureToThrow: Throwable? = null

    fun seedRaw(
        entity: PendingTransactionEntity,
    ) {
        rows[entity.idempotencyKey] = entity
    }

    override suspend fun insert(
        entity: PendingTransactionEntity,
    ) {
        failureToThrow?.let { throw it }
        if (rows.containsKey(entity.idempotencyKey)) {
            throw IllegalStateException("Duplicate primary key ${entity.idempotencyKey}")
        }
        rows[entity.idempotencyKey] = entity
    }

    override suspend fun findByKey(
        idempotencyKey: String,
    ): PendingTransactionEntity? {
        failureToThrow?.let { throw it }
        return rows[idempotencyKey]
    }

    override suspend fun listByPrincipalAndOperation(
        principalId: String,
        operationType: String,
    ): List<PendingTransactionEntity> {
        failureToThrow?.let { throw it }
        return rows.values
            .filter { it.principalId == principalId && it.operationType == operationType }
            .sortedByDescending { it.createdAtEpochSeconds }
    }

    override suspend fun listActiveByPrincipalAndOperation(
        principalId: String,
        operationType: String,
        concludedState: String,
    ): List<PendingTransactionEntity> {
        failureToThrow?.let { throw it }
        return rows.values
            .filter {
                it.principalId == principalId &&
                    it.operationType == operationType &&
                    it.state != concludedState
            }
            .sortedByDescending { it.createdAtEpochSeconds }
    }

    override suspend fun updateState(
        idempotencyKey: String,
        state: String,
        referenceNumber: String?,
        lastKnownStatus: String?,
        updatedAtEpochSeconds: Long,
    ) {
        failureToThrow?.let { throw it }
        val existing = rows[idempotencyKey] ?: return
        rows[idempotencyKey] = existing.copy(
            state = state,
            referenceNumber = referenceNumber,
            lastKnownStatus = lastKnownStatus,
            updatedAtEpochSeconds = updatedAtEpochSeconds,
        )
    }

    override suspend fun deleteByKey(
        idempotencyKey: String,
    ) {
        failureToThrow?.let { throw it }
        rows.remove(idempotencyKey)
    }
}
