package com.kinetix.shop.state.review

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.review.SubmittedReviewRecord

data class OrderReviewsLoadedUiState(
    val order: PlacedOrder,
    val productItems: List<OrderItem>,
    val productRecordsBySku: Map<ProductSku, SubmittedReviewRecord>,
    val productDraftsBySku: Map<ProductSku, ReviewDraftState>,
    val driverRecord: SubmittedReviewRecord?,
    val driverDraft: ReviewDraftState,
    val isRefreshing: Boolean,
    val actionFailure: Failure?,
) : OrderReviewsUiState
