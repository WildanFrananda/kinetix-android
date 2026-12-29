package com.kinetix.shop.ui.screens.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.state.review.OrderReviewsErrorUiState
import com.kinetix.shop.state.review.OrderReviewsLoadedUiState
import com.kinetix.shop.state.review.OrderReviewsLoadingUiState
import com.kinetix.shop.state.review.ReviewDraftState
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.OrderReviewsSkeleton
import com.kinetix.shop.ui.components.OrderStatusBadge
import com.kinetix.shop.ui.components.ReviewCardComposer
import com.kinetix.shop.viewmodels.review.OrderReviewsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderReviewsScreen(
    viewModel: OrderReviewsViewModel,
    onBackToOrder: () -> Unit,
    onViewReviewProof: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val current = state) {
            is OrderReviewsLoadingUiState -> {
                OrderReviewsSkeleton(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            is OrderReviewsErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            is OrderReviewsLoadedUiState -> {
                val order = current.order
                val isEligible = order.status == OrderStatus.DELIVERED ||
                    order.status == OrderStatus.COMPLETED
                val hasCourier = order.driverPrincipalId != null
                val totalTargets = current.totalReviewTargets
                val completedTotal = current.confirmedReviewCount + current.queuedReviewCount

                PullToRefreshBox(
                    isRefreshing = current.isRefreshing,
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val actionFailure = current.actionFailure
                        if (actionFailure != null) {
                            ErrorBannerBlock(
                                failure = actionFailure,
                                onRetry = { viewModel.refresh() },
                            )
                        }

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
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = order.orderNumber.value,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                    )
                                    OrderStatusBadge(status = order.status)
                                }

                                if (isEligible && totalTargets > 0) {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.review_order_progress_format,
                                            totalTargets,
                                            completedTotal,
                                            totalTargets,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (!isEligible) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.review_order_not_eligible_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.review_order_not_eligible_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    OutlinedButton(
                                        onClick = onBackToOrder,
                                        shape = MaterialTheme.shapes.small,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.tracking_back_to_order_action),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        } else {
                            if (current.productItems.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.review_products_section_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                current.productItems.forEach { item ->
                                    val sku = item.productId
                                    val record = current.productRecordsBySku[sku]
                                    val draft = current.productDraftsBySku[sku] ?: ReviewDraftState()
                                    ReviewCardComposer(
                                        title = item.productTitle,
                                        subtitle = item.merchantStoreName ?: sku.value,
                                        submitButtonLabel = stringResource(R.string.review_submit_product_action),
                                        record = record,
                                        draft = draft,
                                        onSelectRating = { rating ->
                                            viewModel.onProductRatingSelected(sku, rating)
                                        },
                                        onCommentChanged = { text ->
                                            viewModel.onProductCommentChanged(sku, text)
                                        },
                                        onSubmit = {
                                            viewModel.submitProductReview(sku)
                                        },
                                        onViewProof = onViewReviewProof,
                                    )
                                }
                            }

                            if (hasCourier) {
                                Text(
                                    text = stringResource(R.string.review_courier_section_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                ReviewCardComposer(
                                    title = stringResource(R.string.review_courier_card_title),
                                    subtitle = null,
                                    submitButtonLabel = stringResource(R.string.review_submit_courier_action),
                                    record = current.driverRecord,
                                    draft = current.driverDraft,
                                    onSelectRating = { rating ->
                                        viewModel.onDriverRatingSelected(rating)
                                    },
                                    onCommentChanged = { text ->
                                        viewModel.onDriverCommentChanged(text)
                                    },
                                    onSubmit = {
                                        viewModel.submitDriverRating()
                                    },
                                    onViewProof = onViewReviewProof,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
