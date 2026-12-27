package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class OrderDetailRoute(
    val orderId: String,
)
