package com.kinetix.shop.state.order

import com.kinetix.shop.core.failure.Failure

data class OrderDetailErrorUiState(
    val failure: Failure,
) : OrderDetailUiState
