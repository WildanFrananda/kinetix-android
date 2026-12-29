package com.kinetix.shop.state.order

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import kotlinx.collections.immutable.ImmutableList

data class OrdersLoadedUiState(
    val orders: ImmutableList<PlacedOrder>,
    val selectedStatus: OrderStatus?,
    val currentPage: Int,
    val pageSize: Int,
    val totalCount: Int,
    val hasMore: Boolean,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val actionFailure: Failure? = null,
) : OrdersUiState
