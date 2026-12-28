package com.kinetix.shop.models.review

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.ProductSku

data class CreateProductReviewInput(
    val orderId: OrderId,
    val productSku: ProductSku,
    val rating: Int,
    val comment: String?,
)
