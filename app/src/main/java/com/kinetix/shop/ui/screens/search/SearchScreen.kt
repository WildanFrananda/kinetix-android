package com.kinetix.shop.ui.screens.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.state.search.SearchErrorUiState
import com.kinetix.shop.state.search.SearchIdleUiState
import com.kinetix.shop.state.search.SearchLoadedUiState
import com.kinetix.shop.state.search.SearchLoadingUiState
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.PaginationControlsRow
import com.kinetix.shop.ui.components.ProductImageBox
import com.kinetix.shop.ui.components.SearchSkeleton
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.search.SearchViewModel

private val SearchSortOptions: List<Pair<String?, Int>> = listOf(
    null to R.string.search_sort_relevance,
    "price_asc" to R.string.search_sort_price_asc,
    "price_desc" to R.string.search_sort_price_desc,
    "newest" to R.string.search_sort_newest,
)

@Composable
fun SearchScreen(
    initialQuery: String = "",
    viewModel: SearchViewModel,
    onSelectProduct: (ProductSku) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalKinetixColors.current
    var queryInput by rememberSaveable { mutableStateOf(initialQuery) }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surface,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = { input ->
                    queryInput = input
                    viewModel.updateQueryAndSuggest(input)
                },
                label = { Text(text = stringResource(R.string.search_field_label)) },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        viewModel.executeSearch(query = queryInput)
                    },
                ),
                modifier = Modifier.weight(1f),
            )
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    viewModel.executeSearch(query = queryInput)
                },
                modifier = Modifier
                    .padding(top = 6.dp)
                    .height(54.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_button),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val loadedState = state as? SearchLoadedUiState

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.search_sort_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(
                    items = SearchSortOptions,
                    key = { (sortKey, _) -> sortKey ?: "relevance" },
                ) { (sortKey, labelRes) ->
                    val isSelected = loadedState?.selectedSort == sortKey
                    FilterChip(
                        selected = isSelected,
                        shape = MaterialTheme.shapes.small,
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.dp,
                        ),
                        onClick = {
                            viewModel.executeSearch(
                                query = queryInput,
                                sort = sortKey,
                            )
                        },
                        label = { Text(text = stringResource(labelRes)) },
                    )
                }
            }
        }

        if (loadedState != null && loadedState.suggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = loadedState.suggestions,
                    key = { suggestion -> suggestion },
                ) { suggestion ->
                    SuggestionChip(
                        shape = MaterialTheme.shapes.small,
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        onClick = {
                            queryInput = suggestion
                            viewModel.executeSearch(query = suggestion)
                        },
                        label = { Text(text = suggestion) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (val current = state) {
            is SearchIdleUiState -> {
                Text(
                    text = stringResource(R.string.search_idle_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is SearchLoadingUiState -> {
                SearchSkeleton()
            }
            is SearchErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = {
                        viewModel.executeSearch(query = queryInput)
                    },
                )
            }
            is SearchLoadedUiState -> {
                if (current.searchResult.indexState.stale) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, extendedColors.warning),
                        colors = CardDefaults.cardColors(
                            containerColor = extendedColors.warningContainer,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.search_stale_index_banner),
                            style = MaterialTheme.typography.labelMedium,
                            color = extendedColors.warning,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (current.searchResult.categoryFacets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.search_category_filter_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            item(key = "facet_all") {
                                val isAllSelected = current.selectedCategorySlug == null
                                FilterChip(
                                    selected = isAllSelected,
                                    shape = MaterialTheme.shapes.small,
                                    colors = chipColors,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isAllSelected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 1.dp,
                                    ),
                                    onClick = {
                                        viewModel.executeSearch(
                                            query = queryInput,
                                            categorySlug = null,
                                            sort = current.selectedSort,
                                        )
                                    },
                                    label = { Text(text = stringResource(R.string.home_category_all)) },
                                )
                            }
                            items(
                                items = current.searchResult.categoryFacets,
                                key = { facet -> facet.value },
                            ) { facet ->
                                val slug = CategorySlug(facet.value)
                                val isFacetSelected = current.selectedCategorySlug == slug
                                FilterChip(
                                    selected = isFacetSelected,
                                    shape = MaterialTheme.shapes.small,
                                    colors = chipColors,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isFacetSelected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 1.dp,
                                    ),
                                    onClick = {
                                        viewModel.executeSearch(
                                            query = queryInput,
                                            categorySlug = slug,
                                            sort = current.selectedSort,
                                        )
                                    },
                                    label = { Text(text = "${facet.value} (${facet.count})") },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Text(
                    text = pluralStringResource(
                        R.plurals.search_results_count,
                        current.searchResult.total,
                        current.searchResult.total,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))

                val pageLimit = current.pageLimit.coerceAtLeast(1)
                val currentPage = (current.currentOffset / pageLimit) + 1
                val totalPages = ((current.searchResult.total + pageLimit - 1) / pageLimit).coerceAtLeast(1)

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(
                        items = current.searchResult.hits,
                        key = { hit -> hit.sku.value },
                    ) { hit ->
                        val formattedPrice = LocaleFormatter.formatMinorMoney(
                            amountMinor = hit.priceMinor,
                            currencyCode = hit.currency,
                        )

                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProduct(hit.sku) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProductImageBox(
                                    imageUrl = hit.imageUrl,
                                    contentDescription = hit.title,
                                    modifier = Modifier.size(72.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (hit.categories.isNotEmpty()) {
                                        Text(
                                            text = hit.categories.joinToString(", ") { it.value }.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = hit.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val storeName = hit.merchantStoreName
                                    if (!storeName.isNullOrBlank()) {
                                        Text(
                                            text = storeName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = formattedPrice,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    if (totalPages > 1) {
                        item(key = "search_pagination") {
                            PaginationControlsRow(
                                currentPage = currentPage,
                                totalPages = totalPages,
                                onPrevious = {
                                    viewModel.executeSearch(
                                        query = current.query,
                                        categorySlug = current.selectedCategorySlug,
                                        sort = current.selectedSort,
                                        offset = (current.currentOffset - pageLimit).coerceAtLeast(0),
                                    )
                                },
                                onNext = {
                                    viewModel.executeSearch(
                                        query = current.query,
                                        categorySlug = current.selectedCategorySlug,
                                        sort = current.selectedSort,
                                        offset = current.currentOffset + pageLimit,
                                    )
                                },
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
