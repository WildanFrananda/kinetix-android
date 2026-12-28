package com.kinetix.shop.repositories.review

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

interface ReviewRepository {
    suspend fun getProductReviews(
        sku: ProductSku,
        page: Int = 1,
    ): Result<ReviewPage>

    suspend fun getMerchantReviews(
        merchantPrincipalId: PrincipalId,
        page: Int = 1,
    ): Result<ReviewPage>

    suspend fun listLocalOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>>

    suspend fun syncMyOrderReviews(
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>>

    suspend fun listAllConfirmedReviews(): Result<List<SubmittedReviewRecord>>

    suspend fun submitProductReview(
        input: CreateProductReviewInput,
    ): Result<ReviewSubmissionOutcome>

    suspend fun submitDriverRating(
        input: CreateDriverRatingInput,
    ): Result<ReviewSubmissionOutcome>

    suspend fun syncPendingReviews(): OutboxFlushOutcome
}
