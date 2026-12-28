package com.kinetix.shop.dto.review

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CreateDriverRatingRequestDto(
    @SerialName("order_id")
    val orderId: String,
    val rating: Int,
    val comment: String? = null,
)
