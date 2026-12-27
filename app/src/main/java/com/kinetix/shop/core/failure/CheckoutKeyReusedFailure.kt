package com.kinetix.shop.core.failure

data class CheckoutKeyReusedFailure(
    val orderNumber: String?,
    override val requestId: String? = null,
) : Failure
