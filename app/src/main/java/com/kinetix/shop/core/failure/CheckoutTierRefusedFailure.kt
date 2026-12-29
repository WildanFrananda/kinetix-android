package com.kinetix.shop.core.failure

import kotlinx.collections.immutable.ImmutableList

data class CheckoutTierRefusedFailure(
    val code: String,
    val requestedTier: String?,
    val availableTiers: ImmutableList<String>,
    override val requestId: String? = null,
) : Failure
