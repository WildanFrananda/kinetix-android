package com.kinetix.shop.dto.review

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MyOrderReviewsResponseDto(
    @SerialName("order_id") val orderId: String,
    @SerialName("product_reviews") val productReviews: List<MyOrderProductReviewDto> = emptyList(),
    @SerialName("driver_rating") val driverRating: MyOrderDriverRatingDto? = null,
)
