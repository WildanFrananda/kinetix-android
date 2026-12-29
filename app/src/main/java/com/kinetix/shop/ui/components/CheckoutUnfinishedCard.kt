package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun CheckoutUnfinishedCard(
    attempt: UnfinishedCheckoutAttempt,
    isBusy: Boolean,
    onRetrySameCheckout: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, extendedColors.warning),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.checkout_unfinished_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = extendedColors.warning,
            )

            Text(
                text = stringResource(R.string.checkout_unfinished_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val orderRef = attempt.orderNumber?.value
            if (!orderRef.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.checkout_unfinished_order_ref_format, orderRef),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            val recipientSummary = listOfNotNull(
                attempt.recipientName?.takeIf { it.isNotBlank() },
                attempt.recipientPhone?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (recipientSummary.isNotEmpty()) {
                Text(
                    text = recipientSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = extendedColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val address = attempt.shippingAddress?.takeIf { it.isNotBlank() }
            if (address != null) {
                Text(
                    text = address,
                    style = MaterialTheme.typography.labelSmall,
                    color = extendedColors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    onClick = onRetrySameCheckout,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.checkout_unfinished_retry_action),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }

                OutlinedButton(
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    onClick = onDiscard,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.checkout_unfinished_discard_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun CheckoutUnfinishedCardPreview() {
    KinetixTheme {
        CheckoutUnfinishedCard(
            attempt = UnfinishedCheckoutAttempt(
                idempotencyKey = IdempotencyKey("idem-checkout-1"),
                shippingAddress = "Jalan Bangka I 1A, Jakarta Selatan",
                recipientName = "Wildan Frananda",
                recipientPhone = "+6281291989453",
                shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
                voucherCode = null,
                orderNumber = OrderNumber("ORD-20261228-0001"),
                state = PendingTransactionState.UNKNOWN_OUTCOME,
                createdAtEpochSeconds = 1_700_000_000L,
                updatedAtEpochSeconds = 1_700_000_010L,
            ),
            isBusy = false,
            onRetrySameCheckout = {},
            onDiscard = {},
        )
    }
}
