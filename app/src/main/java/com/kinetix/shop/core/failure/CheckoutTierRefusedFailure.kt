package com.kinetix.shop.core.failure

data class CheckoutTierRefusedFailure(
    val code: String,
    val requestedTier: String?,
    val availableTiers: List<String>,
    override val requestId: String? = null,
) : Failure
