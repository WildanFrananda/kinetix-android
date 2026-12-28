package com.kinetix.shop.core.failure

data class ReviewAlreadySubmittedFailure(
    val existingReviewId: String?,
    override val requestId: String? = null,
) : Failure
