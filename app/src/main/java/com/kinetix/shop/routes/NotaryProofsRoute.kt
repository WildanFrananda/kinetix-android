package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class NotaryProofsRoute(
    val initialTab: String = "balance",
    val orderNumber: String? = null,
    val reviewId: String? = null,
) : AppRoute
