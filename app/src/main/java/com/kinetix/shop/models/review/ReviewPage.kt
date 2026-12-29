package com.kinetix.shop.models.review

import kotlinx.collections.immutable.ImmutableList

data class ReviewPage(
    val averageRating: Double,
    val totalReviews: Int,
    val currentPage: Int,
    val lastPage: Int,
    val items: ImmutableList<ProductReview>,
) {
    val hasNextPage: Boolean
        get() = currentPage < lastPage
}
