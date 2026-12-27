package com.kinetix.shop.core.failure

data class TopUpGatewayRefusedFailure(
    val referenceNumber: String,
    override val requestId: String? = null,
) : Failure
