package com.kinetix.shop.core.failure

data class TopUpGatewayPendingFailure(
    val referenceNumber: String,
    override val requestId: String? = null,
) : Failure
