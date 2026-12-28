package com.kinetix.shop.fakes

import com.kinetix.shop.services.local.SubmittedReviewDao
import com.kinetix.shop.services.local.SubmittedReviewEntity

class FakeSubmittedReviewDao : SubmittedReviewDao {
    private val rows = linkedMapOf<String, SubmittedReviewEntity>()
    var failureToThrow: Exception? = null

    fun seedRaw(
        entity: SubmittedReviewEntity,
    ) {
        rows[entity.targetKey] = entity
    }

    fun allRows(): List<SubmittedReviewEntity> = rows.values.toList()

    override suspend fun upsert(
        entity: SubmittedReviewEntity,
    ) {
        failureToThrow?.let { throw it }
        rows[entity.targetKey] = entity
    }

    override suspend fun findByTargetKey(
        targetKey: String,
    ): SubmittedReviewEntity? {
        failureToThrow?.let { throw it }
        return rows[targetKey]
    }

    override suspend fun listByPrincipalAndOrder(
        principalId: String,
        orderId: String,
    ): List<SubmittedReviewEntity> {
        failureToThrow?.let { throw it }
        return rows.values
            .filter { it.principalId == principalId && it.orderId == orderId }
            .sortedBy { it.createdAtEpochSeconds }
    }

    override suspend fun listConfirmedByPrincipal(
        principalId: String,
        confirmedStatus: String,
    ): List<SubmittedReviewEntity> {
        failureToThrow?.let { throw it }
        return rows.values
            .filter {
                it.principalId == principalId &&
                    it.syncStatus == confirmedStatus &&
                    it.reviewId != null
            }
            .sortedByDescending { it.updatedAtEpochSeconds }
    }

    override suspend fun updateFailureState(
        targetKey: String,
        syncStatus: String,
        lastErrorCode: String?,
        updatedAtEpochSeconds: Long,
    ) {
        failureToThrow?.let { throw it }
        val existing = rows[targetKey] ?: return
        rows[targetKey] = existing.copy(
            syncStatus = syncStatus,
            lastErrorCode = lastErrorCode,
            updatedAtEpochSeconds = updatedAtEpochSeconds,
        )
    }
}
