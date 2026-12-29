package com.kinetix.shop.state.review

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.SubmittedReviewRecord
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap

data class OrderReviewsLoadedUiState(
    val order: PlacedOrder,
    val productItems: ImmutableList<OrderItem>,
    val productRecordsBySku: ImmutableMap<ProductSku, SubmittedReviewRecord>,
    val productDraftsBySku: ImmutableMap<ProductSku, ReviewDraftState>,
    val driverRecord: SubmittedReviewRecord?,
    val driverDraft: ReviewDraftState,
    val isRefreshing: Boolean,
    val actionFailure: Failure?,
) : OrderReviewsUiState {
    val totalReviewTargets: Int = productItems.size + if (order.driverPrincipalId != null) 1 else 0
    val confirmedReviewCount: Int = productRecordsBySku.values.count {
        it.syncStatus == ReviewSyncStatus.CONFIRMED
    } + if (driverRecord?.syncStatus == ReviewSyncStatus.CONFIRMED) 1 else 0
    val queuedReviewCount: Int = productRecordsBySku.values.count {
        it.syncStatus == ReviewSyncStatus.QUEUED
    } + if (driverRecord?.syncStatus == ReviewSyncStatus.QUEUED) 1 else 0
}
