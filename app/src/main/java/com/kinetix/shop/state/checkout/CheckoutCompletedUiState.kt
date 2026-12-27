package com.kinetix.shop.state.checkout

import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.checkout.PlacedOrder

data class CheckoutCompletedUiState(
    val order: PlacedOrder,
    val remainingCart: Cart?,
    val cartRefreshFailed: Boolean = false,
) : CheckoutUiState
