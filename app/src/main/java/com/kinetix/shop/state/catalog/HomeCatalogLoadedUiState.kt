package com.kinetix.shop.state.catalog

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.catalog.Category
import com.kinetix.shop.models.catalog.ProductPage
import com.kinetix.shop.models.ids.CategorySlug
import kotlinx.collections.immutable.ImmutableList

data class HomeCatalogLoadedUiState(
    val categories: ImmutableList<Category>,
    val selectedCategorySlug: CategorySlug?,
    val productPage: ProductPage,
    val categoriesUnavailable: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshFailure: Failure? = null,
) : HomeCatalogUiState
