package com.kinetix.shop.state.review

import com.kinetix.shop.core.failure.Failure

data class ReviewDraftState(
    val rating: Int = 0,
    val comment: String = "",
    val isSubmitting: Boolean = false,
    val error: Failure? = null,
)
