package com.kinetix.shop.models.order

import com.kinetix.shop.models.checkout.PlacedOrder
import kotlinx.collections.immutable.ImmutableList

data class OrderPage(
    val items: ImmutableList<PlacedOrder>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Int,
) {
    val hasNextPage: Boolean
        get() = page.toLong() * pageSize.toLong() < totalCount.toLong() && page < MAX_SUPPORTED_PAGE

    companion object {
        private const val MAX_SUPPORTED_PAGE = 10_000
    }
}
