package com.kinetix.shop.models.catalog

import com.kinetix.shop.models.common.DataOrigin
import kotlinx.collections.immutable.ImmutableList

data class ProductPage(
    val totalCount: Int,
    val page: Int,
    val pageSize: Int,
    val items: ImmutableList<ProductSummary>,
    val dataOrigin: DataOrigin = DataOrigin.LIVE,
    val cachedAtEpochSeconds: Long? = null,
) {
    val hasNextPage: Boolean
        get() = page * pageSize < totalCount
}
