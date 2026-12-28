package com.kinetix.shop.ui.screens.order

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.state.order.OrderDetailErrorUiState
import com.kinetix.shop.state.order.OrderDetailLoadedUiState
import com.kinetix.shop.state.order.OrderDetailLoadingUiState
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.OrderDetailSkeleton
import com.kinetix.shop.ui.components.OrderStatusBadge
import com.kinetix.shop.ui.theme.KinetixPalette
import com.kinetix.shop.viewmodels.order.OrderDetailViewModel
import java.math.BigDecimal

@Composable
fun OrderDetailScreen(
    viewModel: OrderDetailViewModel,
    onTrackDelivery: (OrderId) -> Unit,
    onReviewOrder: (OrderId) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val loaded = state as? OrderDetailLoadedUiState

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.order_detail_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (state !is OrderDetailLoadingUiState) {
                TextButton(
                    enabled = loaded?.isRefreshing != true,
                    shape = MaterialTheme.shapes.small,
                    onClick = { viewModel.refresh() },
                ) {
                    Text(
                        text = stringResource(R.string.orders_refresh),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        when (val current = state) {
            is OrderDetailLoadingUiState -> {
                OrderDetailSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is OrderDetailErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is OrderDetailLoadedUiState -> {
                val order = current.order
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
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
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = order.orderNumber.value,
                                    style = MaterialTheme.typography.titleLarge.copy(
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

                            Text(
                                text = stringResource(
                                    R.string.order_detail_placed_at_format,
                                    LocaleFormatter.formatIsoTimestamp(order.createdAt),
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = KinetixPalette.TextMuted,
                            )
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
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
                                text = stringResource(R.string.order_detail_delivery_section_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.order_detail_address_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KinetixPalette.TextMuted,
                                )
                                Text(
                                    text = order.shippingAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.order_detail_tier_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextMuted,
                                )
                                Text(
                                    text = order.shippingServiceTier,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (order.distanceKm > 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.order_detail_distance_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KinetixPalette.TextMuted,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.order_detail_distance_format,
                                            order.distanceKm,
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.TextSecondary,
                                    )
                                }
                            }

                            Surface(
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (order.driverPrincipalId != null) {
                                        stringResource(R.string.order_detail_courier_delivered_note)
                                    } else {
                                        stringResource(R.string.order_detail_courier_pending_note)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (order.driverPrincipalId != null) {
                                        KinetixPalette.SuccessMint
                                    } else {
                                        KinetixPalette.TextSecondary
                                    },
                                    modifier = Modifier.padding(12.dp),
                                )
                            }

                            if (order.status == OrderStatus.PAID ||
                                order.status == OrderStatus.PROCESSING_FULFILLMENT
                            ) {
                                Button(
                                    onClick = { onTrackDelivery(order.id) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.order_detail_track_delivery_action),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            } else if (order.status == OrderStatus.DELIVERED ||
                                order.status == OrderStatus.COMPLETED
                            ) {
                                Button(
                                    onClick = { onReviewOrder(order.id) },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = stringResource(R.string.order_detail_review_order_action),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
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
                                text = stringResource(R.string.order_detail_items_section_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            order.items.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.outline,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.checkout_item_quantity_format,
                                                item.quantity,
                                                item.productTitle,
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.cart_item_unit_price_format,
                                                LocaleFormatter.formatMoney(
                                                    amount = item.unitPrice,
                                                    currencyCode = "IDR",
                                                ),
                                            ),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = KinetixPalette.TextMuted,
                                        )
                                    }
                                    Text(
                                        text = LocaleFormatter.formatMoney(
                                            amount = item.lineSubtotal,
                                            currencyCode = "IDR",
                                        ),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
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
                                text = stringResource(R.string.order_detail_payment_section_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_completed_subtotal_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextSecondary,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = order.subtotal,
                                        currencyCode = "IDR",
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (order.discountAmount > BigDecimal.ZERO) {
                                val discountLabel = if (!order.appliedVoucher.isNullOrBlank()) {
                                    "${stringResource(R.string.checkout_completed_discount_label)} (${order.appliedVoucher})"
                                } else {
                                    stringResource(R.string.checkout_completed_discount_label)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = discountLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KinetixPalette.SuccessMint,
                                    )
                                    Text(
                                        text = "-${LocaleFormatter.formatMoney(order.discountAmount, "IDR")}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.SuccessMint,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.checkout_completed_shipping_label_format,
                                        order.shippingServiceTier,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KinetixPalette.TextSecondary,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = order.finalShippingFee,
                                        currencyCode = "IDR",
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            if (order.shippingDiscount > BigDecimal.ZERO) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_completed_shipping_discount_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = KinetixPalette.SuccessMint,
                                    )
                                    Text(
                                        text = "-${LocaleFormatter.formatMoney(order.shippingDiscount, "IDR")}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = KinetixPalette.SuccessMint,
                                    )
                                }
                            }

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.order_detail_final_total_label),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = order.finalTotal,
                                        currencyCode = "IDR",
                                    ),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
