package com.kinetix.shop.ui.screens.order

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.state.order.OrdersErrorUiState
import com.kinetix.shop.state.order.OrdersLoadedUiState
import com.kinetix.shop.state.order.OrdersLoadingUiState
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.OrderSummaryCard
import com.kinetix.shop.ui.components.OrdersSkeleton
import com.kinetix.shop.viewmodels.order.OrdersViewModel

private val OrderFilterOptions: List<Pair<OrderStatus?, Int>> = listOf(
    null to R.string.orders_filter_all,
    OrderStatus.PAID to R.string.order_status_paid,
    OrderStatus.PROCESSING_FULFILLMENT to R.string.order_status_processing_fulfillment,
    OrderStatus.DELIVERED to R.string.order_status_delivered,
    OrderStatus.COMPLETED to R.string.order_status_completed,
    OrderStatus.PENDING_PAYMENT to R.string.order_status_pending_payment,
    OrderStatus.CANCELLED to R.string.order_status_cancelled,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(
    viewModel: OrdersViewModel,
    onSelectOrder: (OrderId) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedStatus = when (val current = state) {
        is OrdersLoadedUiState -> current.selectedStatus
        is OrdersErrorUiState -> current.selectedStatus
        is OrdersLoadingUiState -> null
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyRow(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = OrderFilterOptions,
                key = { (status, _) -> status?.wireName ?: "ALL" },
            ) { (status, labelRes) ->
                val isSelected = selectedStatus == status
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { selected = isSelected }
                        .clickable(
                            role = Role.Tab,
                            onClick = { viewModel.selectStatus(status) },
                        ),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }

        when (val current = state) {
            is OrdersLoadingUiState -> {
                OrdersSkeleton(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }

            is OrdersErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }

            is OrdersLoadedUiState -> {
                PullToRefreshBox(
                    isRefreshing = current.isRefreshing,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .fillMaxWidth(),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val actionFailure = current.actionFailure
                        if (actionFailure != null) {
                            item(
                                key = "orders_action_error",
                                contentType = "error_banner",
                            ) {
                                ErrorBannerBlock(
                                    failure = actionFailure,
                                    onRetry = {
                                        if (current.hasMore && current.orders.isNotEmpty()) {
                                            viewModel.loadNextPage()
                                        } else {
                                            viewModel.refresh()
                                        }
                                    },
                                )
                            }
                        }

                        if (current.orders.isEmpty()) {
                            item(
                                key = "orders_empty",
                                contentType = "empty_state",
                            ) {
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (current.selectedStatus != null) {
                                                stringResource(R.string.orders_empty_filtered_title)
                                            } else {
                                                stringResource(R.string.orders_empty_title)
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = if (current.selectedStatus != null) {
                                                stringResource(R.string.orders_empty_filtered_subtitle)
                                            } else {
                                                stringResource(R.string.orders_empty_subtitle)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                        if (current.selectedStatus != null) {
                                            OutlinedButton(
                                                shape = MaterialTheme.shapes.small,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                                onClick = { viewModel.selectStatus(null) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.orders_show_all_action),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                items = current.orders,
                                key = { order -> order.id.value },
                                contentType = { "order_card" },
                            ) { order ->
                                OrderSummaryCard(
                                    order = order,
                                    onClick = { onSelectOrder(order.id) },
                                )
                            }

                            if (current.hasMore) {
                                item(
                                    key = "orders_load_more",
                                    contentType = "load_more",
                                ) {
                                    OutlinedButton(
                                        enabled = !current.isLoadingMore && !current.isRefreshing,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        onClick = { viewModel.loadNextPage() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = if (current.isLoadingMore) {
                                                stringResource(R.string.orders_load_more_loading)
                                            } else {
                                                stringResource(R.string.orders_load_more_idle)
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
