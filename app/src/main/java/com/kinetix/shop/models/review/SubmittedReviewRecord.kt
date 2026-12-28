package com.kinetix.shop.models.review

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId

data class SubmittedReviewRecord(
    val targetKey: String,
    val principalId: PrincipalId,
    val orderId: OrderId,
    val targetType: ReviewTargetType,
    val productSku: ProductSku?,
    val reviewId: ReviewId?,
    val rating: Int,
    val comment: String?,
    val syncStatus: ReviewSyncStatus,
    val lastErrorCode: String?,
    val createdAtEpochSeconds: Long,
    val updatedAtEpochSeconds: Long,
)
