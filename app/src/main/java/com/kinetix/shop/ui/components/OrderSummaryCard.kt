package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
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
fun OrderSummaryCard(
    order: PlacedOrder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val formattedDate = LocaleFormatter.formatIsoTimestamp(order.createdAt)
    val subtitle = if (order.shippingServiceTier.isNotBlank()) {
        "$formattedDate · ${ShippingTierLabel.resolve(order.shippingServiceTier)}"
    } else {
        formattedDate
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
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

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = extendedColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val firstItem = order.items.firstOrNull()
            if (firstItem != null) {
                val extraCount = order.items.size - 1
                val previewText = if (extraCount > 0) {
                    pluralStringResource(
                        R.plurals.orders_item_preview_more_format,
                        extraCount,
                        firstItem.productTitle,
                        firstItem.quantity,
                        extraCount,
                    )
                } else {
                    stringResource(
                        R.string.orders_item_preview_single_format,
                        firstItem.productTitle,
                        firstItem.quantity,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProductImageBox(
                        imageUrl = firstItem.imageUrl,
                        contentDescription = firstItem.productTitle,
                        modifier = Modifier.size(44.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val storeName = firstItem.merchantStoreName
                        if (!storeName.isNullOrBlank()) {
                            Text(
                                text = storeName,
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.orders_total_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = extendedColors.textMuted,
                    )
                    Text(
                        text = LocaleFormatter.formatMoney(
                            amount = order.finalTotal,
                            currencyCode = "IDR",
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Text(
                    text = stringResource(R.string.orders_view_details),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Preview(showBackground = true, backgroundColor = 0xFF131210, fontScale = 1.5f)
@Composable
private fun OrderSummaryCardPreview() {
    KinetixTheme {
        OrderSummaryCard(
            order = PlacedOrder(
                id = OrderId("019a0000-0000-7000-8000-000000000001"),
                orderNumber = OrderNumber("ORD-20261228-8AA3A287"),
                customerPrincipalId = PrincipalId("buyer-1"),
                merchantPrincipalId = PrincipalId("merchant-1"),
                driverPrincipalId = null,
                status = OrderStatus.COMPLETED,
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
                        merchantStoreName = "Kinetix Official Store",
                    ),
                ),
            ),
            onClick = {},
        )
    }
}
