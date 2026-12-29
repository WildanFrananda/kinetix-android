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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal

@Composable
fun WalletUnfinishedTopUpCard(
    item: TrackedTopUpItem,
    isBusy: Boolean,
    onFinish: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val methodLabel = when (item.requestedPaymentMethod) {
        TopUpPaymentMethod.MIDTRANS_VA -> {
            val bankName = item.requestedBank?.wireName
            if (bankName != null) {
                stringResource(R.string.wallet_method_va_bank_format, bankName)
            } else {
                stringResource(R.string.wallet_method_va)
            }
        }

        TopUpPaymentMethod.MIDTRANS_QRIS -> stringResource(R.string.wallet_method_qris)
        TopUpPaymentMethod.UNKNOWN -> stringResource(R.string.wallet_status_unknown)
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.wallet_unfinished_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = extendedColors.warning,
                )

                val requestedAmount = item.requestedAmountRupiah
                if (requestedAmount != null) {
                    Text(
                        text = LocaleFormatter.formatMoney(
                            amount = BigDecimal.valueOf(requestedAmount),
                            currencyCode = "IDR",
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Text(
                text = methodLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = stringResource(R.string.wallet_unfinished_message),
                style = MaterialTheme.typography.bodySmall,
                color = extendedColors.textMuted,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wallet_unfinished_dismiss_action),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Button(
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    onClick = onFinish,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wallet_unfinished_finish_action),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun WalletUnfinishedTopUpCardPreview() {
    KinetixTheme {
        WalletUnfinishedTopUpCard(
            item = TrackedTopUpItem(
                idempotencyKey = IdempotencyKey("idem-topup-2"),
                state = PendingTransactionState.UNKNOWN_OUTCOME,
                requestedAmountRupiah = 250_000L,
                requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                requestedBank = VirtualAccountBank.BNI,
                referenceNumber = null,
                status = null,
                liveRecord = null,
                createdAtEpochSeconds = 1_700_000_000L,
                updatedAtEpochSeconds = 1_700_000_000L,
            ),
            isBusy = false,
            onFinish = {},
            onDismiss = {},
        )
    }
}
