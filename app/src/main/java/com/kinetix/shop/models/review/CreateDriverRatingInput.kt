package com.kinetix.shop.models.review

import com.kinetix.shop.models.ids.OrderId

data class CreateDriverRatingInput(
    val orderId: OrderId,
    val rating: Int,
    val comment: String?,
)
