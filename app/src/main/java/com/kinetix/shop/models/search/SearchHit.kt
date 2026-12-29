package com.kinetix.shop.models.search

import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import kotlinx.collections.immutable.ImmutableList

data class SearchHit(
    val sku: ProductSku,
    val merchantPrincipalId: PrincipalId,
    val merchantStoreName: String? = null,
    val title: String,
    val description: String?,
    val imageUrl: String? = null,
    val categories: ImmutableList<CategorySlug>,
    val priceMinor: Long,
    val currency: String,
)
