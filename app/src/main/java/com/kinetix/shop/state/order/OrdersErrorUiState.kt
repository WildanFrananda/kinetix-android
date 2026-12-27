package com.kinetix.shop.state.order

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.OrderStatus

data class OrdersErrorUiState(
    val failure: Failure,
    val selectedStatus: OrderStatus? = null,
) : OrdersUiState
