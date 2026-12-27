package com.kinetix.shop.state.order

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.PlacedOrder

data class OrderDetailLoadedUiState(
    val order: PlacedOrder,
    val isRefreshing: Boolean = false,
    val actionFailure: Failure? = null,
) : OrderDetailUiState
