package com.kinetix.shop.models.search

import kotlinx.collections.immutable.ImmutableList

data class ProductSearchResult(
    val total: Int,
    val hits: ImmutableList<SearchHit>,
    val categoryFacets: ImmutableList<SearchFacetCount>,
    val indexState: SearchIndexState,
)
