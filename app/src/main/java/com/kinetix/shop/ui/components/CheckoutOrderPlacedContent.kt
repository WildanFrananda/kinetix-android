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
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.ui.theme.KinetixPalette
import java.math.BigDecimal

@Composable
fun CheckoutOrderPlacedContent(
    order: PlacedOrder,
    remainingCart: Cart?,
    cartRefreshFailed: Boolean,
    onBackToCart: () -> Unit,
    onContinueShopping: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (statusLabelRes, statusColor) = when (order.status) {
        OrderStatus.PENDING_PAYMENT -> R.string.order_status_pending_payment to KinetixPalette.WarningAmber
        OrderStatus.PAID -> R.string.order_status_paid to KinetixPalette.SuccessMint
        OrderStatus.PROCESSING_FULFILLMENT -> R.string.order_status_processing_fulfillment to KinetixPalette.InfoBlue
        OrderStatus.SHIPPED -> R.string.order_status_shipped to KinetixPalette.InfoBlue
        OrderStatus.DELIVERED -> R.string.order_status_delivered to KinetixPalette.SuccessMint
        OrderStatus.COMPLETED -> R.string.order_status_completed to KinetixPalette.SuccessMint
        OrderStatus.CANCELLED -> R.string.order_status_cancelled to KinetixPalette.DangerRed
        OrderStatus.REFUNDED -> R.string.order_status_refunded to KinetixPalette.TextMuted
        OrderStatus.UNKNOWN -> R.string.order_status_unknown to KinetixPalette.TextMuted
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
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, statusColor),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(statusLabelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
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
                    color = KinetixPalette.TextSecondary,
                )

                Text(
                    text = order.shippingAddress,
                    style = MaterialTheme.typography.bodySmall,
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
                            color = KinetixPalette.TextSecondary,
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

                if (order.discountAmount.compareTo(BigDecimal.ZERO) > 0) {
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

                if (order.shippingDiscount.compareTo(BigDecimal.ZERO) > 0) {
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
                border = BorderStroke(1.dp, KinetixPalette.InfoBlue),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.checkout_completed_remaining_cart_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = KinetixPalette.TextSecondary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else if (cartRefreshFailed) {
            Surface(
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, KinetixPalette.WarningAmber),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.checkout_completed_cart_refresh_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = KinetixPalette.TextSecondary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Button(
            shape = MaterialTheme.shapes.small,
            onClick = onContinueShopping,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.checkout_completed_continue_shopping),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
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
