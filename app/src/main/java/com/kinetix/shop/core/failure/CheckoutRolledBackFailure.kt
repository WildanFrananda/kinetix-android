package com.kinetix.shop.core.failure

data class CheckoutRolledBackFailure(
    val orderNumber: String?,
    val rolledBack: Boolean,
    val replayed: Boolean,
    val reasonCategory: CheckoutRollbackReasonCategory,
    override val requestId: String? = null,
) : Failure
