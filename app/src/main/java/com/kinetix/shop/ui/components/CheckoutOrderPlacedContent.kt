package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf

@Composable
fun CheckoutOrderPlacedContent(
    order: PlacedOrder,
    remainingCart: Cart?,
    cartRefreshFailed: Boolean,
    onViewOrder: () -> Unit,
    onBackToCart: () -> Unit,
    onContinueShopping: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val statusColor = when (order.status) {
        OrderStatus.PENDING_PAYMENT -> extendedColors.warning
        OrderStatus.PAID -> extendedColors.success
        OrderStatus.PROCESSING_FULFILLMENT -> extendedColors.info
        OrderStatus.SHIPPED -> extendedColors.info
        OrderStatus.DELIVERED -> extendedColors.success
        OrderStatus.COMPLETED -> extendedColors.success
        OrderStatus.CANCELLED -> MaterialTheme.colorScheme.error
        OrderStatus.REFUNDED -> extendedColors.textMuted
        OrderStatus.UNKNOWN -> extendedColors.textMuted
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, statusColor),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.checkout_completed_title),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OrderStatusBadge(status = order.status)
                }

                Text(
                    text = stringResource(
                        R.string.checkout_completed_order_number_format,
                        order.orderNumber.value,
                    ),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )

                Text(
                    text = stringResource(R.string.checkout_completed_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = order.shippingAddress,
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textMuted,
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
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.checkout_item_quantity_format,
                                item.quantity,
                                item.productTitle,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                        )
                        Text(
                            text = LocaleFormatter.formatMoney(
                                amount = item.lineSubtotal,
                                currencyCode = "IDR",
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                ) {
                    Text(
                        text = stringResource(R.string.checkout_completed_subtotal_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = extendedColors.success,
                        )
                        Text(
                            text = "-${LocaleFormatter.formatMoney(order.discountAmount, "IDR")}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = extendedColors.success,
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
                            ShippingTierLabel.resolve(order.shippingServiceTier),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = extendedColors.success,
                        )
                        Text(
                            text = "-${LocaleFormatter.formatMoney(order.shippingDiscount, "IDR")}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = extendedColors.success,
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
                        text = stringResource(R.string.checkout_completed_final_total_label),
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

        if (remainingCart != null && remainingCart.items.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, extendedColors.info),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.checkout_completed_remaining_cart_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else if (cartRefreshFailed) {
            Surface(
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, extendedColors.warning),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.checkout_completed_cart_refresh_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Button(
            shape = MaterialTheme.shapes.small,
            onClick = onViewOrder,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.checkout_completed_view_order),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            onClick = onContinueShopping,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.checkout_completed_continue_shopping),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            onClick = onBackToCart,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.checkout_back_to_cart),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun CheckoutOrderPlacedContentPreview() {
    KinetixTheme {
        CheckoutOrderPlacedContent(
            order = PlacedOrder(
                id = OrderId("019a0000-0000-7000-8000-000000000001"),
                orderNumber = OrderNumber("ORD-20261228-7F3A9C1B"),
                customerPrincipalId = PrincipalId("buyer-1"),
                merchantPrincipalId = PrincipalId("merchant-1"),
                driverPrincipalId = null,
                status = OrderStatus.PAID,
                subtotal = BigDecimal("50000"),
                discountAmount = BigDecimal.ZERO,
                appliedVoucher = null,
                finalTotal = BigDecimal("59750"),
                shippingAddress = "Jalan Bangka I 1A, Jakarta Selatan",
                shippingServiceTier = "KINETIX_REGULAR",
                baseShippingFee = BigDecimal("9750"),
                shippingDiscount = BigDecimal.ZERO,
                finalShippingFee = BigDecimal("9750"),
                distanceKm = 2.05,
                shippingQuoteBasis = "DISTANCE_QUOTED",
                createdAt = "2026-12-28T05:00:00Z",
                items = persistentListOf(
                    OrderItem(
                        id = "item-1",
                        productId = ProductSku("ELC-KB-RGB-TKL01"),
                        productTitle = "Mechanical Keyboard RGB TKL",
                        unitPrice = BigDecimal("50000"),
                        quantity = 1,
                        lineSubtotal = BigDecimal("50000"),
                    ),
                ),
            ),
            remainingCart = null,
            cartRefreshFailed = false,
            onViewOrder = {},
            onBackToCart = {},
            onContinueShopping = {},
        )
    }
}
