package com.kinetix.shop.models.wallet

import kotlinx.collections.immutable.ImmutableList

data class TopUpHistoryPage(
    val items: ImmutableList<TopUpHistoryItem>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Long,
) {
    val hasNextPage: Boolean
        get() = page.toLong() * pageSize.toLong() < totalCount
}
