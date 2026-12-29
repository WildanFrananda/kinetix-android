package com.kinetix.shop.repositories.review

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.ReviewAlreadySubmittedFailure
import com.kinetix.shop.core.failure.SignInDelayedFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.dto.review.CreateDriverRatingRequestDto
import com.kinetix.shop.dto.review.CreateProductReviewRequestDto
import com.kinetix.shop.dto.review.ReviewItemDto
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import com.kinetix.shop.models.outbox.OutboxOperationType
import com.kinetix.shop.models.review.CreateDriverRatingInput
import com.kinetix.shop.models.review.CreateProductReviewInput
import com.kinetix.shop.models.review.ProductReview
import com.kinetix.shop.models.review.ReviewPage
import com.kinetix.shop.models.review.ReviewSubmissionConfirmed
import com.kinetix.shop.models.review.ReviewSubmissionOutcome
import com.kinetix.shop.models.review.ReviewSubmissionQueued
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.services.local.OutboxStore
import com.kinetix.shop.services.local.SubmittedReviewStore
import com.kinetix.shop.services.outbox.OutboxProcessor
import com.kinetix.shop.services.outbox.OutboxSyncScheduler
import com.kinetix.shop.services.remote.ReviewApiService
import com.kinetix.shop.services.review.ReviewInputSanitizer
import kotlinx.coroutines.CancellationException
import com.kinetix.shop.services.review.ReviewWriteErrorClassifier
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json

@Singleton
class ReviewRepositoryImpl @Inject constructor(
    private val apiService: ReviewApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionRepository: SessionRepository,
    private val submittedReviewStore: SubmittedReviewStore,
    private val outboxStore: OutboxStore,
    private val outboxProcessor: OutboxProcessor,
    private val outboxSyncScheduler: OutboxSyncScheduler,
    private val reviewWriteErrorClassifier: ReviewWriteErrorClassifier,
    private val json: Json,
    private val clock: Clock,
) : ReviewRepository {
    override suspend fun getProductReviews(
        sku: ProductSku,
        page: Int,
    ): Result<ReviewPage> {
        return safeApiCaller.execute(
            call = {
                apiService.listProductReviews(
                    productSku = sku.value,
                    page = page,
                )
            },
            transform = { dto ->
                Ok(
                    ReviewPage(
                        averageRating = dto.averageRating,
                        totalReviews = dto.totalReviews,
                        currentPage = dto.currentPage,
                        lastPage = dto.lastPage,
                        items = dto.data.map { mapReview(it) }.toImmutableList(),
                    )
                )
            },
        )
    }

    override suspend fun getMerchantReviews(
        merchantPrincipalId: PrincipalId,
        page: Int,
    ): Result<ReviewPage> {
        return safeApiCaller.execute(
            call = {
                apiService.listMerchantReviews(
                    merchantPrincipalId = merchantPrincipalId.value,
                    page = page,
                )
            },
            transform = { dto ->
                Ok(
                    ReviewPage(
                        averageRating = dto.averageRating,
                        totalReviews = dto.totalReviews,
                        currentPage = dto.currentPage,
                        lastPage = dto.lastPage,
                        items = dto.data.map { mapReview(it) }.toImmutableList(),
                    )
                )
            },
        )
    }

    override suspend fun listLocalOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        val principalId = sessionRepository.currentSession.value?.principalId
            ?: return Err(UnauthorizedFailure(code = "NOT_SIGNED_IN"))
        return submittedReviewStore.listByOrder(
            principalId = principalId,
            orderId = orderId,
        )
    }

    override suspend fun syncMyOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        val normalizedOrderUuid = ReviewInputSanitizer.normalizeOrderUuid(orderId)
            ?: return listLocalOrderReviews(orderId)
        val normalizedOrderId = OrderId(normalizedOrderUuid)

        val remoteResult = sessionRepository.withValidSession { session ->
            val fetched = safeApiCaller.execute(
                call = {
                    apiService.getMyOrderReviews(
                        bearerToken = "Bearer ${session.accessToken}",
                        orderId = normalizedOrderUuid,
                    )
                },
                transform = { dto -> Ok(dto) },
            )
            when (fetched) {
                is Ok -> {
                    val synced = mutableListOf<SubmittedReviewRecord>()
                    fetched.value.productReviews.forEach { reviewDto ->
                        val sku = ProductSku(reviewDto.productId.trim())
                        val targetKey = ReviewInputSanitizer.productReviewTargetKey(
                            principalId = session.principalId,
                            normalizedOrderUuid = normalizedOrderUuid,
                            productSku = sku,
                        )
                        val saved = persistConfirmedRecord(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.PRODUCT_REVIEW,
                            productSku = sku,
                            reviewId = ReviewId(reviewDto.id),
                            rating = reviewDto.rating,
                            comment = reviewDto.comment,
                        )
                        safeRemoveOutboxEntry(targetKey)
                        synced.add(saved)
                    }
                    fetched.value.driverRating?.let { ratingDto ->
                        val targetKey = ReviewInputSanitizer.driverRatingTargetKey(
                            principalId = session.principalId,
                            normalizedOrderUuid = normalizedOrderUuid,
                        )
                        val saved = persistConfirmedRecord(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.DRIVER_RATING,
                            productSku = null,
                            reviewId = ReviewId(ratingDto.id),
                            rating = ratingDto.rating,
                            comment = ratingDto.comment,
                        )
                        safeRemoveOutboxEntry(targetKey)
                        synced.add(saved)
                    }
                    when (val merged = submittedReviewStore.listByOrder(session.principalId, normalizedOrderId)) {
                        is Ok -> merged
                        is Err -> Ok(synced)
                    }
                }

                is Err -> fetched
            }
        }

        return when (remoteResult) {
            is Ok -> remoteResult
            is Err -> listLocalOrderReviews(normalizedOrderId)
        }
    }

    override suspend fun listAllConfirmedReviews(): Result<List<SubmittedReviewRecord>> {
        val principalId = sessionRepository.currentSession.value?.principalId
            ?: return Err(UnauthorizedFailure(code = "NOT_SIGNED_IN"))
        return submittedReviewStore.listConfirmedByPrincipal(principalId)
    }

    override suspend fun submitProductReview(
        input: CreateProductReviewInput,
    ): Result<ReviewSubmissionOutcome> {
        val normalizedOrderUuid = ReviewInputSanitizer.normalizeOrderUuid(input.orderId)
            ?: return Err(ClientValidationFailure(ClientValidationReason.REVIEW_ORDER_ID_INVALID))

        val sanitizedSku = input.productSku.value.replace("\u0000", "").trim()
        if (sanitizedSku.isEmpty()) {
            return Err(ClientValidationFailure(ClientValidationReason.REVIEW_PRODUCT_SKU_REQUIRED))
        }

        if (input.rating !in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING) {
            return Err(ClientValidationFailure(ClientValidationReason.REVIEW_RATING_INVALID))
        }

        val sanitizedComment = ReviewInputSanitizer.stripNulAndTrim(input.comment)
        if (sanitizedComment != null && sanitizedComment.length > NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.REVIEW_COMMENT_TOO_LONG))
        }

        val productSku = ProductSku(sanitizedSku)
        val normalizedOrderId = OrderId(normalizedOrderUuid)
        val requestDto = CreateProductReviewRequestDto(
            orderId = normalizedOrderUuid,
            productId = productSku.value,
            rating = input.rating,
            comment = sanitizedComment,
        )
        val payloadJson = json.encodeToString(
            CreateProductReviewRequestDto.serializer(),
            requestDto,
        )

        return sessionRepository.withValidSession { session ->
            val targetKey = ReviewInputSanitizer.productReviewTargetKey(
                principalId = session.principalId,
                normalizedOrderUuid = normalizedOrderUuid,
                productSku = productSku,
            )

            val networkResult = safeApiCaller.execute(
                call = {
                    apiService.createProductReview(
                        bearerToken = "Bearer ${session.accessToken}",
                        request = requestDto,
                    )
                },
                onErrorOverride = reviewWriteErrorClassifier::classify,
                transform = { dto ->
                    Ok(ReviewId(dto.id))
                },
            )

            when (networkResult) {
                is Ok -> {
                    val record = persistConfirmedRecord(
                        targetKey = targetKey,
                        principalId = session.principalId,
                        orderId = normalizedOrderId,
                        targetType = ReviewTargetType.PRODUCT_REVIEW,
                        productSku = productSku,
                        reviewId = networkResult.value,
                        rating = input.rating,
                        comment = sanitizedComment,
                    )
                    safeRemoveOutboxEntry(targetKey)
                    Ok(
                        ReviewSubmissionConfirmed(
                            record = record,
                            alreadySubmitted = false,
                        )
                    )
                }

                is Err -> {
                    val failure = networkResult.failure
                    if (failure is ReviewAlreadySubmittedFailure && !failure.existingReviewId.isNullOrBlank()) {
                        val record = persistConfirmedRecord(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.PRODUCT_REVIEW,
                            productSku = productSku,
                            reviewId = ReviewId(failure.existingReviewId),
                            rating = input.rating,
                            comment = sanitizedComment,
                        )
                        safeRemoveOutboxEntry(targetKey)
                        return@withValidSession Ok(
                            ReviewSubmissionConfirmed(
                                record = record,
                                alreadySubmitted = true,
                            )
                        )
                    }

                    if (isOutboxRetryEligible(failure)) {
                        enqueueAndRecordReview(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.PRODUCT_REVIEW,
                            operationType = OutboxOperationType.PRODUCT_REVIEW_SUBMIT,
                            productSku = productSku,
                            rating = input.rating,
                            comment = sanitizedComment,
                            payloadJson = payloadJson,
                        )
                    } else {
                        networkResult
                    }
                }
            }
        }
    }

    override suspend fun submitDriverRating(
        input: CreateDriverRatingInput,
    ): Result<ReviewSubmissionOutcome> {
        val normalizedOrderUuid = ReviewInputSanitizer.normalizeOrderUuid(input.orderId)
            ?: return Err(ClientValidationFailure(ClientValidationReason.REVIEW_ORDER_ID_INVALID))

        if (input.rating !in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING) {
            return Err(ClientValidationFailure(ClientValidationReason.REVIEW_RATING_INVALID))
        }

        val sanitizedComment = ReviewInputSanitizer.stripNulAndTrim(input.comment)
        if (sanitizedComment != null && sanitizedComment.length > NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.REVIEW_COMMENT_TOO_LONG))
        }

        val normalizedOrderId = OrderId(normalizedOrderUuid)
        val requestDto = CreateDriverRatingRequestDto(
            orderId = normalizedOrderUuid,
            rating = input.rating,
            comment = sanitizedComment,
        )
        val payloadJson = json.encodeToString(
            CreateDriverRatingRequestDto.serializer(),
            requestDto,
        )

        return sessionRepository.withValidSession { session ->
            val targetKey = ReviewInputSanitizer.driverRatingTargetKey(
                principalId = session.principalId,
                normalizedOrderUuid = normalizedOrderUuid,
            )

            val networkResult = safeApiCaller.execute(
                call = {
                    apiService.createDriverRating(
                        bearerToken = "Bearer ${session.accessToken}",
                        request = requestDto,
                    )
                },
                onErrorOverride = reviewWriteErrorClassifier::classify,
                transform = { dto ->
                    Ok(ReviewId(dto.id))
                },
            )

            when (networkResult) {
                is Ok -> {
                    val record = persistConfirmedRecord(
                        targetKey = targetKey,
                        principalId = session.principalId,
                        orderId = normalizedOrderId,
                        targetType = ReviewTargetType.DRIVER_RATING,
                        productSku = null,
                        reviewId = networkResult.value,
                        rating = input.rating,
                        comment = sanitizedComment,
                    )
                    safeRemoveOutboxEntry(targetKey)
                    Ok(
                        ReviewSubmissionConfirmed(
                            record = record,
                            alreadySubmitted = false,
                        )
                    )
                }

                is Err -> {
                    val failure = networkResult.failure
                    if (failure is ReviewAlreadySubmittedFailure && !failure.existingReviewId.isNullOrBlank()) {
                        val record = persistConfirmedRecord(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.DRIVER_RATING,
                            productSku = null,
                            reviewId = ReviewId(failure.existingReviewId),
                            rating = input.rating,
                            comment = sanitizedComment,
                        )
                        safeRemoveOutboxEntry(targetKey)
                        return@withValidSession Ok(
                            ReviewSubmissionConfirmed(
                                record = record,
                                alreadySubmitted = true,
                            )
                        )
                    }

                    if (isOutboxRetryEligible(failure)) {
                        enqueueAndRecordReview(
                            targetKey = targetKey,
                            principalId = session.principalId,
                            orderId = normalizedOrderId,
                            targetType = ReviewTargetType.DRIVER_RATING,
                            operationType = OutboxOperationType.DRIVER_RATING_SUBMIT,
                            productSku = null,
                            rating = input.rating,
                            comment = sanitizedComment,
                            payloadJson = payloadJson,
                        )
                    } else {
                        networkResult
                    }
                }
            }
        }
    }

    override suspend fun syncPendingReviews(): OutboxFlushOutcome {
        return outboxProcessor.flushPendingEntries()
    }

    private suspend fun enqueueAndRecordReview(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        operationType: OutboxOperationType,
        productSku: ProductSku?,
        rating: Int,
        comment: String?,
        payloadJson: String,
    ): Result<ReviewSubmissionOutcome> {
        outboxStore.enqueue(
            principalId = principalId,
            operationType = operationType,
            dedupeKey = targetKey,
            payloadJson = payloadJson,
        )
        val savedQueued = submittedReviewStore.saveQueued(
            targetKey = targetKey,
            principalId = principalId,
            orderId = orderId,
            targetType = targetType,
            productSku = productSku,
            rating = rating,
            comment = comment,
        )
        outboxSyncScheduler.scheduleSync()
        val now = clock.nowEpochSeconds()
        val record = when (savedQueued) {
            is Ok -> savedQueued.value
            is Err -> SubmittedReviewRecord(
                targetKey = targetKey,
                principalId = principalId,
                orderId = orderId,
                targetType = targetType,
                productSku = productSku,
                reviewId = null,
                rating = rating,
                comment = comment,
                syncStatus = ReviewSyncStatus.QUEUED,
                lastErrorCode = null,
                createdAtEpochSeconds = now,
                updatedAtEpochSeconds = now,
            )
        }
        return Ok(ReviewSubmissionQueued(record = record))
    }

    private suspend fun persistConfirmedRecord(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        productSku: ProductSku?,
        reviewId: ReviewId,
        rating: Int,
        comment: String?,
    ): SubmittedReviewRecord {
        val now = clock.nowEpochSeconds()
        return when (
            val saved = submittedReviewStore.saveConfirmed(
                targetKey = targetKey,
                principalId = principalId,
                orderId = orderId,
                targetType = targetType,
                productSku = productSku,
                reviewId = reviewId,
                rating = rating,
                comment = comment,
            )
        ) {
            is Ok -> saved.value
            is Err -> SubmittedReviewRecord(
                targetKey = targetKey,
                principalId = principalId,
                orderId = orderId,
                targetType = targetType,
                productSku = productSku,
                reviewId = reviewId,
                rating = rating,
                comment = comment,
                syncStatus = ReviewSyncStatus.CONFIRMED,
                lastErrorCode = null,
                createdAtEpochSeconds = now,
                updatedAtEpochSeconds = now,
            )
        }
    }

    private suspend fun safeRemoveOutboxEntry(
        dedupeKey: String,
    ) {
        try {
            outboxStore.removeByDedupeKey(dedupeKey)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
        }
    }

    private fun isOutboxRetryEligible(
        failure: Failure,
    ): Boolean {
        return when (failure) {
            is NetworkFailure,
            is TimeoutFailure,
            is UnavailableFailure,
            is UnknownOutcomeFailure,
            is RateLimitedFailure,
            is SignInDelayedFailure -> true

            else -> false
        }
    }

    private fun mapReview(
        dto: ReviewItemDto,
    ): ProductReview {
        return ProductReview(
            id = ReviewId(dto.id),
            productSku = ProductSku(dto.productId),
            rating = dto.rating,
            comment = dto.comment,
            createdAt = dto.createdAt,
            merchantPrincipalId = dto.merchantPrincipalId?.let { PrincipalId(it) },
        )
    }
}
