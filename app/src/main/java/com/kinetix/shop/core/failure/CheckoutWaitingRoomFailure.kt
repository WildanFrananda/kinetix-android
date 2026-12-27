package com.kinetix.shop.core.failure

data class CheckoutWaitingRoomFailure(
    val position: Int?,
    val ahead: Int?,
    val totalQueued: Int?,
    val pollAfterSeconds: Int,
    override val requestId: String? = null,
) : Failure
