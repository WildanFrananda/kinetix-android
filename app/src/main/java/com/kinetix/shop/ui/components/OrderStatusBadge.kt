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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun OrderStatusBadge(
    status: OrderStatus,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val (labelRes, color) = when (status) {
        OrderStatus.PENDING_PAYMENT -> R.string.order_status_pending_payment to extendedColors.warning
        OrderStatus.PAID -> R.string.order_status_paid to extendedColors.success
        OrderStatus.PROCESSING_FULFILLMENT -> R.string.order_status_processing_fulfillment to extendedColors.info
        OrderStatus.SHIPPED -> R.string.order_status_shipped to extendedColors.info
        OrderStatus.DELIVERED -> R.string.order_status_delivered to extendedColors.success
        OrderStatus.COMPLETED -> R.string.order_status_completed to extendedColors.success
        OrderStatus.CANCELLED -> R.string.order_status_cancelled to MaterialTheme.colorScheme.error
        OrderStatus.REFUNDED -> R.string.order_status_refunded to extendedColors.textMuted
        OrderStatus.UNKNOWN -> R.string.order_status_unknown to extendedColors.textMuted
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

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun OrderStatusBadgePreview() {
    KinetixTheme {
        OrderStatusBadge(status = OrderStatus.DELIVERED)
    }
}
