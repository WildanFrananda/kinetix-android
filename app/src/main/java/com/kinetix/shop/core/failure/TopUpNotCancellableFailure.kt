package com.kinetix.shop.core.failure

data class TopUpNotCancellableFailure(
    val referenceNumber: String,
    val currentStatus: String,
    override val requestId: String? = null,
) : Failure
