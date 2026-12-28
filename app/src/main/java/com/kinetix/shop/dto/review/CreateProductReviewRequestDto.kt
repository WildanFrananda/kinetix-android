package com.kinetix.shop.dto.review

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreateProductReviewRequestDto(
    @SerialName("order_id")
    val orderId: String,
    @SerialName("product_id")
    val productId: String,
    val rating: Int,
    val comment: String? = null,
)
