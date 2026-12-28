package com.kinetix.shop.state.review

import com.kinetix.shop.core.failure.Failure

data class OrderReviewsErrorUiState(
    val failure: Failure,
) : OrderReviewsUiState
