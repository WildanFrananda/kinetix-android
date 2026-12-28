package com.kinetix.shop.models.wallet

data class TopUpHistoryPage(
    val items: List<TopUpHistoryItem>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Long,
) {
    val hasNextPage: Boolean
        get() = page.toLong() * pageSize.toLong() < totalCount
}
