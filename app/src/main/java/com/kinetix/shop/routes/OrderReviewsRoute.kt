package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class OrderReviewsRoute(
    val orderId: String,
) : AppRoute
