package com.kinetix.shop.routes

import kotlinx.serialization.Serializable

@Serializable
data class WalletRoute(
    val prefillAmountRupiah: Long = 0L,
) : AppRoute
