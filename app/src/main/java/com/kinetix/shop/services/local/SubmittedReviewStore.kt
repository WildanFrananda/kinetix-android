package com.kinetix.shop.services.local

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord

interface SubmittedReviewStore {
    suspend fun saveConfirmed(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        productSku: ProductSku?,
        reviewId: ReviewId,
        rating: Int,
        comment: String?,
    ): Result<SubmittedReviewRecord>

    suspend fun saveQueued(
        targetKey: String,
        principalId: PrincipalId,
        orderId: OrderId,
        targetType: ReviewTargetType,
        productSku: ProductSku?,
        rating: Int,
        comment: String?,
    ): Result<SubmittedReviewRecord>

    suspend fun markPermanentFailure(
        targetKey: String,
        errorCode: String,
    ): Result<UnitSentinel>

    suspend fun listByOrder(
        principalId: PrincipalId,
        orderId: OrderId,
    ): Result<List<SubmittedReviewRecord>>

    suspend fun listConfirmedByPrincipal(
        principalId: PrincipalId,
    ): Result<List<SubmittedReviewRecord>>
}
