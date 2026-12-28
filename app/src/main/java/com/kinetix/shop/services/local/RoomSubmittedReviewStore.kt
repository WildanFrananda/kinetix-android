package com.kinetix.shop.services.local

import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.services.telemetry.CrashReporter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

@Singleton
class RoomSubmittedReviewStore @Inject constructor(
    private val dao: SubmittedReviewDao,
    private val clock: Clock,
    private val crashReporter: CrashReporter,
) : SubmittedReviewStore {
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
        return runLedgerOperation("save_confirmed_review") {
            val now = clock.nowEpochSeconds()
            val existing = dao.findByTargetKey(targetKey)
            val normalizedOrderId = orderId.value.trim().lowercase(Locale.ROOT)
            val entity = SubmittedReviewEntity(
                targetKey = targetKey,
                principalId = principalId.value,
                orderId = normalizedOrderId,
                targetType = targetType.name,
                productSku = productSku?.value,
                reviewId = reviewId.value,
                rating = rating,
                comment = comment,
                syncStatus = ReviewSyncStatus.CONFIRMED.name,
                lastErrorCode = null,
                createdAtEpochSeconds = existing?.createdAtEpochSeconds ?: now,
                updatedAtEpochSeconds = now,
            )
            dao.upsert(entity)
            decodeEntity(entity)
        }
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
        return runLedgerOperation("save_queued_review") {
            val now = clock.nowEpochSeconds()
            val existing = dao.findByTargetKey(targetKey)
            val normalizedOrderId = orderId.value.trim().lowercase(Locale.ROOT)
            val entity = SubmittedReviewEntity(
                targetKey = targetKey,
                principalId = principalId.value,
                orderId = normalizedOrderId,
                targetType = targetType.name,
                productSku = productSku?.value,
                reviewId = existing?.reviewId,
                rating = rating,
                comment = comment,
                syncStatus = ReviewSyncStatus.QUEUED.name,
                lastErrorCode = null,
                createdAtEpochSeconds = existing?.createdAtEpochSeconds ?: now,
                updatedAtEpochSeconds = now,
            )
            dao.upsert(entity)
            decodeEntity(entity)
        }
    }

    override suspend fun markPermanentFailure(
        targetKey: String,
        errorCode: String,
    ): Result<UnitSentinel> {
        return runLedgerOperation("mark_review_permanent_failure") {
            dao.updateFailureState(
                targetKey = targetKey,
                syncStatus = ReviewSyncStatus.FAILED_PERMANENT.name,
                lastErrorCode = errorCode,
                updatedAtEpochSeconds = clock.nowEpochSeconds(),
            )
            Ok(UnitSentinel)
        }
    }

    override suspend fun listByOrder(
        principalId: PrincipalId,
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        return runLedgerOperation("list_reviews_by_order") {
            val normalizedOrderId = orderId.value.trim().lowercase(Locale.ROOT)
            val entities = dao.listByPrincipalAndOrder(
                principalId = principalId.value,
                orderId = normalizedOrderId,
            )
            decodeList(entities)
        }
    }

    override suspend fun listConfirmedByPrincipal(
        principalId: PrincipalId,
    ): Result<List<SubmittedReviewRecord>> {
        return runLedgerOperation("list_confirmed_reviews_by_principal") {
            val entities = dao.listConfirmedByPrincipal(
                principalId = principalId.value,
                confirmedStatus = ReviewSyncStatus.CONFIRMED.name,
            )
            decodeList(entities)
        }
    }

    private fun decodeList(
        entities: List<SubmittedReviewEntity>,
    ): Result<List<SubmittedReviewRecord>> {
        val decoded = mutableListOf<SubmittedReviewRecord>()
        for (entity in entities) {
            when (val result = decodeEntity(entity)) {
                is Ok -> decoded.add(result.value)
                is Err -> return result
            }
        }
        return Ok(decoded)
    }

    private fun decodeEntity(
        entity: SubmittedReviewEntity,
    ): Result<SubmittedReviewRecord> {
        val targetType = ReviewTargetType.entries.firstOrNull {
            it.name == entity.targetType
        }
        val syncStatus = ReviewSyncStatus.entries.firstOrNull {
            it.name == entity.syncStatus
        }
        if (targetType == null || syncStatus == null) {
            crashReporter.recordNonFatal(
                throwable = IllegalStateException(
                    "Corrupt submitted review row: targetType=${entity.targetType}, syncStatus=${entity.syncStatus}"
                ),
                contextMap = mapOf(
                    "ledger_table" to "submitted_reviews",
                    "target_type" to entity.targetType,
                    "sync_status" to entity.syncStatus,
                ),
            )
            return Err(
                StorageFailure(
                    reason = StorageFailureReason.CORRUPT_RECORD,
                )
            )
        }

        return Ok(
            SubmittedReviewRecord(
                targetKey = entity.targetKey,
                principalId = PrincipalId(entity.principalId),
                orderId = OrderId(entity.orderId),
                targetType = targetType,
                productSku = entity.productSku?.let { ProductSku(it) },
                reviewId = entity.reviewId?.takeIf { it.isNotBlank() }?.let { ReviewId(it) },
                rating = entity.rating,
                comment = entity.comment,
                syncStatus = syncStatus,
                lastErrorCode = entity.lastErrorCode,
                createdAtEpochSeconds = entity.createdAtEpochSeconds,
                updatedAtEpochSeconds = entity.updatedAtEpochSeconds,
            )
        )
    }

    private suspend fun <T> runLedgerOperation(
        operation: String,
        block: suspend () -> Result<T>,
    ): Result<T> {
        return try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            crashReporter.recordNonFatal(
                throwable = exception,
                contextMap = mapOf(
                    "ledger_table" to "submitted_reviews",
                    "ledger_operation" to operation,
                ),
            )
            Err(
                StorageFailure(
                    reason = StorageFailureReason.LEDGER_UNAVAILABLE,
                )
            )
        }
    }
}
