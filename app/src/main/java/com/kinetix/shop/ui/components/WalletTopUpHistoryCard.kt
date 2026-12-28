package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal

@Composable
fun WalletTopUpHistoryCard(
    item: TopUpHistoryItem,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val statusColor = when (item.status) {
        TopUpStatus.SUCCESS -> extendedColors.success
        TopUpStatus.PENDING -> extendedColors.warning
        TopUpStatus.NEEDS_ATTENTION -> extendedColors.warning
        TopUpStatus.CANCELLED,
        TopUpStatus.EXPIRED,
        TopUpStatus.FAILED -> MaterialTheme.colorScheme.error
        TopUpStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabelRes = when (item.status) {
        TopUpStatus.PENDING -> R.string.wallet_status_pending
        TopUpStatus.SUCCESS -> R.string.wallet_status_success
        TopUpStatus.CANCELLED -> R.string.wallet_status_cancelled
        TopUpStatus.FAILED -> R.string.wallet_status_failed
        TopUpStatus.EXPIRED -> R.string.wallet_status_expired
        TopUpStatus.NEEDS_ATTENTION -> R.string.wallet_status_needs_attention
        TopUpStatus.UNKNOWN -> R.string.wallet_status_unknown
    }
    val methodLabel = when (item.paymentMethod) {
        TopUpPaymentMethod.MIDTRANS_VA -> {
            val bankLabel = item.bank?.wireName
            if (bankLabel != null) {
                stringResource(R.string.wallet_method_va_bank_format, bankLabel)
            } else {
                stringResource(R.string.wallet_method_va)
            }
        }
        TopUpPaymentMethod.MIDTRANS_QRIS -> stringResource(R.string.wallet_method_qris)
        TopUpPaymentMethod.UNKNOWN -> stringResource(R.string.wallet_status_unknown)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = methodLabel,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, statusColor),
                ) {
                    Text(
                        text = stringResource(statusLabelRes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.referenceNumber.value,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = LocaleFormatter.formatIsoTimestamp(item.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = LocaleFormatter.formatMoney(
                        amount = item.amount,
                        currencyCode = "IDR",
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun WalletTopUpHistoryCardPreview() {
    KinetixTheme {
        WalletTopUpHistoryCard(
            item = TopUpHistoryItem(
                referenceNumber = TopUpReference("TOPUP-20261228-0001"),
                status = TopUpStatus.SUCCESS,
                amount = BigDecimal("100000"),
                adminFee = BigDecimal("4500"),
                totalAmount = BigDecimal("104500"),
                paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                bank = VirtualAccountBank.BCA,
                createdAt = "2026-12-28T05:00:00Z",
            ),
        )
    }
}
