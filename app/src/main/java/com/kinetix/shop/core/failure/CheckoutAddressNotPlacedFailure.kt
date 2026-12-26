package com.kinetix.shop.core.failure

data class CheckoutAddressNotPlacedFailure(
    val reasonCode: String?,
    override val requestId: String? = null,
) : Failure
