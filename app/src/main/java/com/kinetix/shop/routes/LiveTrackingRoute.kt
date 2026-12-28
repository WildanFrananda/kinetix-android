package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class LiveTrackingRoute(
    val orderId: String,
) : AppRoute
