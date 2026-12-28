package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import com.kinetix.shop.models.review.CreateDriverRatingInput
import com.kinetix.shop.models.review.CreateProductReviewInput
import com.kinetix.shop.models.review.ReviewPage
import com.kinetix.shop.models.review.ReviewSubmissionOutcome
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.repositories.review.ReviewRepository

class FakeReviewRepository : ReviewRepository {
    var productReviewsResult: Result<ReviewPage> = Err(
        UnavailableFailure("NOT_CONFIGURED", null)
    )
    var merchantReviewsResult: Result<ReviewPage> = Err(
        UnavailableFailure("NOT_CONFIGURED", null)
    )
    var localOrderReviewsHandler: suspend (OrderId) -> Result<List<SubmittedReviewRecord>> = {
        Ok(emptyList())
    }
    var syncMyOrderReviewsHandler: (suspend (OrderId) -> Result<List<SubmittedReviewRecord>>)? = null
    var confirmedReviewsResult: Result<List<SubmittedReviewRecord>> = Ok(emptyList())
    var submitProductReviewHandler: suspend (CreateProductReviewInput) -> Result<ReviewSubmissionOutcome> = {
        Err(UnavailableFailure("NOT_CONFIGURED", null))
    }
    var submitDriverRatingHandler: suspend (CreateDriverRatingInput) -> Result<ReviewSubmissionOutcome> = {
        Err(UnavailableFailure("NOT_CONFIGURED", null))
    }
    var syncPendingReviewsHandler: suspend () -> OutboxFlushOutcome = {
        OutboxFlushOutcome.COMPLETED
    }

    var syncCalls: Int = 0
    val submittedProductInputs = mutableListOf<CreateProductReviewInput>()
    val submittedDriverInputs = mutableListOf<CreateDriverRatingInput>()

    override suspend fun getProductReviews(
        sku: ProductSku,
        page: Int,
    ): Result<ReviewPage> {
        return productReviewsResult
    }

    override suspend fun getMerchantReviews(
        merchantPrincipalId: PrincipalId,
        page: Int,
    ): Result<ReviewPage> {
        return merchantReviewsResult
    }

    override suspend fun listLocalOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        return localOrderReviewsHandler(orderId)
    }

    override suspend fun syncMyOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>> {
        return syncMyOrderReviewsHandler?.invoke(orderId) ?: localOrderReviewsHandler(orderId)
    }

    override suspend fun listAllConfirmedReviews(): Result<List<SubmittedReviewRecord>> {
        return confirmedReviewsResult
    }

    override suspend fun submitProductReview(
        input: CreateProductReviewInput,
    ): Result<ReviewSubmissionOutcome> {
        submittedProductInputs.add(input)
        return submitProductReviewHandler(input)
    }

    override suspend fun submitDriverRating(
        input: CreateDriverRatingInput,
    ): Result<ReviewSubmissionOutcome> {
        submittedDriverInputs.add(input)
        return submitDriverRatingHandler(input)
    }

    override suspend fun syncPendingReviews(): OutboxFlushOutcome {
        syncCalls += 1
        return syncPendingReviewsHandler()
    }
}
