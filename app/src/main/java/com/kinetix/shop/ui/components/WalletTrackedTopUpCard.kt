package com.kinetix.shop.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kinetix.shop.R
import com.kinetix.shop.core.config.ImageUrlSanitizer
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.TopUpInstructions
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletTrackedTopUpCard(
    item: TrackedTopUpItem,
    isHighlighted: Boolean,
    isCheckingStatus: Boolean,
    isCancelling: Boolean,
    onCheckStatus: () -> Unit,
    onCancelTopUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extendedColors = LocalKinetixColors.current
    var copiedVaNumber by remember(item.referenceNumber?.value) { mutableStateOf(false) }

    val live = item.liveRecord
    val effectiveStatus = live?.status ?: item.status ?: TopUpStatus.PENDING
    val effectiveMethod = live?.paymentMethod ?: item.requestedPaymentMethod
    val headlineAmount = live?.totalAmount ?: live?.amount ?: item.requestedAmountRupiah?.let { BigDecimal.valueOf(it) }
    val instructions = live?.instructions
    val bankCode = instructions?.bank ?: item.requestedBank?.wireName
    val referenceValue = (live?.referenceNumber ?: item.referenceNumber)?.value

    val methodLabel = when (effectiveMethod) {
        TopUpPaymentMethod.MIDTRANS_VA -> {
            if (!bankCode.isNullOrBlank()) {
                stringResource(R.string.wallet_method_va_bank_format, bankCode)
            } else {
                stringResource(R.string.wallet_method_va)
            }
        }

        TopUpPaymentMethod.MIDTRANS_QRIS -> stringResource(R.string.wallet_method_qris)
        TopUpPaymentMethod.UNKNOWN -> stringResource(R.string.wallet_status_unknown)
    }

    val (statusLabelRes, statusColor) = when (effectiveStatus) {
        TopUpStatus.PENDING -> R.string.wallet_status_pending to extendedColors.warning
        TopUpStatus.SUCCESS -> R.string.wallet_status_success to extendedColors.success
        TopUpStatus.CANCELLED -> R.string.wallet_status_cancelled to extendedColors.textMuted
        TopUpStatus.FAILED -> R.string.wallet_status_failed to MaterialTheme.colorScheme.error
        TopUpStatus.EXPIRED -> R.string.wallet_status_expired to extendedColors.textMuted
        TopUpStatus.NEEDS_ATTENTION -> R.string.wallet_status_needs_attention to extendedColors.info
        TopUpStatus.UNKNOWN -> R.string.wallet_status_unknown to extendedColors.textMuted
    }

    val cardBorderColor = if (isHighlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, cardBorderColor),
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isHighlighted) {
                Text(
                    text = stringResource(R.string.wallet_limit_pending_redirect_notice),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (live != null && effectiveStatus == TopUpStatus.PENDING) {
                            Text(
                                text = stringResource(R.string.wallet_total_to_pay_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.textMuted,
                            )
                        }
                        Text(
                            text = if (headlineAmount != null) {
                                LocaleFormatter.formatMoney(
                                    amount = headlineAmount,
                                    currencyCode = "IDR",
                                )
                            } else {
                                referenceValue.orEmpty()
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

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

                if (live != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.wallet_breakdown_credit_format,
                                LocaleFormatter.formatMoney(
                                    amount = live.amount,
                                    currencyCode = "IDR",
                                ),
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.wallet_breakdown_admin_fee_format,
                                LocaleFormatter.formatMoney(
                                    amount = live.adminFee,
                                    currencyCode = "IDR",
                                ),
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = extendedColors.textMuted,
                        )
                    }
                }

                val subtitle = if (!referenceValue.isNullOrBlank()) {
                    "$methodLabel · $referenceValue"
                } else {
                    methodLabel
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (effectiveStatus == TopUpStatus.PENDING) {
                val vaNumber = instructions?.virtualAccountNumber?.takeIf { it.isNotBlank() }
                val qrCodeUrl = instructions?.qrCodeUrl?.takeIf { it.isNotBlank() }
                val sanitizedQrUrl = ImageUrlSanitizer.sanitizeHttpsUrl(qrCodeUrl)
                val expiresAt = instructions?.expiresAt?.takeIf { it.isNotBlank() }

                if (live == null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_status_not_checked_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else if (vaNumber != null) {
                    val formattedVa = vaNumber.chunked(4).joinToString(" ")
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.wallet_va_number_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = extendedColors.textMuted,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = formattedVa,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )

                                OutlinedButton(
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    onClick = {
                                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText(
                                                "virtual_account",
                                                vaNumber,
                                            )
                                        )
                                        copiedVaNumber = true
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = if (copiedVaNumber) {
                                            stringResource(R.string.wallet_copied_action)
                                        } else {
                                            stringResource(R.string.wallet_copy_action)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (copiedVaNumber) {
                                            extendedColors.success
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }

                            if (expiresAt != null) {
                                Text(
                                    text = stringResource(R.string.wallet_expires_format, expiresAt),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = extendedColors.textMuted,
                                )
                            }
                        }
                    }
                } else if (qrCodeUrl != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.wallet_qris_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (sanitizedQrUrl != null) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = extendedColors.tile,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        AsyncImage(
                                            model = sanitizedQrUrl,
                                            contentDescription = stringResource(R.string.wallet_qris_content_description),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(196.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.wallet_qris_unavailable),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.warning,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (expiresAt != null) {
                                Text(
                                    text = stringResource(R.string.wallet_expires_format, expiresAt),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = extendedColors.textMuted,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, extendedColors.warning),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_instructions_pending_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (!referenceValue.isNullOrBlank()) {
                    val actionIdle = !isCheckingStatus && !isCancelling
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            enabled = actionIdle,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            onClick = onCheckStatus,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = if (isCheckingStatus) {
                                    stringResource(R.string.wallet_check_status_checking)
                                } else {
                                    stringResource(R.string.wallet_check_status_idle)
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        OutlinedButton(
                            enabled = actionIdle,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            onClick = onCancelTopUp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = if (isCancelling) {
                                    stringResource(R.string.wallet_cancel_topup_cancelling)
                                } else {
                                    stringResource(R.string.wallet_cancel_topup_idle)
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            } else if (effectiveStatus == TopUpStatus.NEEDS_ATTENTION) {
                Text(
                    text = stringResource(R.string.wallet_needs_attention_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.info,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun WalletTrackedTopUpCardPreview() {
    KinetixTheme {
        WalletTrackedTopUpCard(
            item = TrackedTopUpItem(
                idempotencyKey = IdempotencyKey("idem-topup-1"),
                state = PendingTransactionState.AWAITING_SETTLEMENT,
                requestedAmountRupiah = 100_000L,
                requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                requestedBank = VirtualAccountBank.BCA,
                referenceNumber = TopUpReference("TOPUP-20261228-0001"),
                status = TopUpStatus.PENDING,
                liveRecord = TopUpRecord(
                    referenceNumber = TopUpReference("TOPUP-20261228-0001"),
                    status = TopUpStatus.PENDING,
                    amount = BigDecimal("100000"),
                    adminFee = BigDecimal("4500"),
                    totalAmount = BigDecimal("104500"),
                    paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                    instructions = TopUpInstructions(
                        bank = "BCA",
                        virtualAccountNumber = "70012845561937",
                        qrCodeUrl = null,
                        expiresAt = "2026-12-28T10:00:00Z",
                    ),
                ),
                createdAtEpochSeconds = 1_700_000_000L,
                updatedAtEpochSeconds = 1_700_000_000L,
            ),
            isHighlighted = true,
            isCheckingStatus = false,
            isCancelling = false,
            onCheckStatus = {},
            onCancelTopUp = {},
        )
    }
}
