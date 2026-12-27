package com.kinetix.shop.core.failure

data class TopUpLimitExceededFailure(
    val code: String,
    val limitAmount: String? = null,
    val referenceNumber: String? = null,
    override val requestId: String? = null,
) : Failure
