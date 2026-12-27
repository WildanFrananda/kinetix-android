package com.kinetix.shop.state.checkout

import com.kinetix.shop.core.failure.Failure

data class CheckoutErrorUiState(
    val failure: Failure,
) : CheckoutUiState
