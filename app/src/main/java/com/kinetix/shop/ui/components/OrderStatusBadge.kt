package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.ui.theme.KinetixPalette

@Composable
fun OrderStatusBadge(
    status: OrderStatus,
    modifier: Modifier = Modifier,
) {
    val (labelRes, color) = when (status) {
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

    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        border = BorderStroke(1.dp, color),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
