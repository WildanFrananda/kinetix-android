package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.services.local.SubmittedReviewStore
import java.util.Locale

class FakeSubmittedReviewStore(
    private val nowProvider: () -> Long = { 1_700_000_000L },
) : SubmittedReviewStore {
    private val recordsByKey = linkedMapOf<String, SubmittedReviewRecord>()

    fun allRecords(): List<SubmittedReviewRecord> = recordsByKey.values.toList()

    override suspend fun saveConfirmed(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        productSku: ProductSku?,
        reviewId: ReviewId,
        rating: Int,
        comment: String?,
    ): Result<SubmittedReviewRecord> {
        val now = nowProvider()
        val existing = recordsByKey[targetKey]
        val record = SubmittedReviewRecord(
            targetKey = targetKey,
            principalId = principalId,
            orderId = OrderId(orderId.value.lowercase(Locale.ROOT)),
            targetType = targetType,
            productSku = productSku,
            reviewId = reviewId,
            rating = rating,
            comment = comment,
            syncStatus = ReviewSyncStatus.CONFIRMED,
            lastErrorCode = null,
            createdAtEpochSeconds = existing?.createdAtEpochSeconds ?: now,
            updatedAtEpochSeconds = now,
        )
        recordsByKey[targetKey] = record
        return Ok(record)
    }

    override suspend fun saveQueued(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        productSku: ProductSku?,
        rating: Int,
        comment: String?,
    ): Result<SubmittedReviewRecord> {
        val now = nowProvider()
        val existing = recordsByKey[targetKey]
        val record = SubmittedReviewRecord(
            targetKey = targetKey,
            principalId = principalId,
            orderId = OrderId(orderId.value.lowercase(Locale.ROOT)),
            targetType = targetType,
            productSku = productSku,
            reviewId = existing?.reviewId,
            rating = rating,
            comment = comment,
            syncStatus = ReviewSyncStatus.QUEUED,
            lastErrorCode = null,
            createdAtEpochSeconds = existing?.createdAtEpochSeconds ?: now,
            updatedAtEpochSeconds = now,
        )
        recordsByKey[targetKey] = record
        return Ok(record)
    }

    override suspend fun markPermanentFailure(
        targetKey: String,
        errorCode: String,
    ): Result<UnitSentinel> {
        val existing = recordsByKey[targetKey]
        if (existing != null) {
            recordsByKey[targetKey] = existing.copy(
                syncStatus = ReviewSyncStatus.FAILED_PERMANENT,
                lastErrorCode = errorCode,
                updatedAtEpochSeconds = nowProvider(),
            )
        }
        return Ok(UnitSentinel)
    }

    override suspend fun listByOrder(
        principalId: PrincipalId,
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        val normalized = orderId.value.lowercase(Locale.ROOT)
        return Ok(
            recordsByKey.values.filter {
                it.principalId == principalId && it.orderId.value == normalized
            }
        )
    }

    override suspend fun listConfirmedByPrincipal(
        principalId: PrincipalId,
    ): Result<List<SubmittedReviewRecord>> {
        return Ok(
            recordsByKey.values.filter {
                it.principalId == principalId &&
                    it.syncStatus == ReviewSyncStatus.CONFIRMED &&
                    it.reviewId != null
            }
        )
    }
}
