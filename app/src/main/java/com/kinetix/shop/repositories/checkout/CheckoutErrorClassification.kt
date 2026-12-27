package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.failure.Failure

data class CheckoutErrorClassification(
    val disposition: CheckoutKeyDisposition,
    val failure: Failure,
    val orderNumber: String? = null,
)
