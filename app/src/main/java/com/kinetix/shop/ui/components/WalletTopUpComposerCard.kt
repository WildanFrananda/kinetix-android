package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

private val WalletTopUpPresets: List<Pair<Long, Int>> = listOf(
    50_000L to R.string.wallet_preset_50k,
    100_000L to R.string.wallet_preset_100k,
    250_000L to R.string.wallet_preset_250k,
    500_000L to R.string.wallet_preset_500k,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletTopUpComposerCard(
    amountInput: String,
    selectedMethod: TopUpPaymentMethod,
    selectedBank: VirtualAccountBank,
    policy: TopUpPolicy?,
    activePendingCount: Int,
    isTopUpEnabled: Boolean,
    isLedgerAvailable: Boolean,
    isSubmitting: Boolean,
    onAmountChanged: (String) -> Unit,
    onSelectPresetAmount: (Long) -> Unit,
    onSelectMethod: (TopUpPaymentMethod) -> Unit,
    onSelectBank: (VirtualAccountBank) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val amountVisualTransformation = remember { ThousandsSeparatorVisualTransformation() }
    val isPendingSlotFull = policy != null && (
        policy.isPendingSlotFull ||
            (policy.maximumPendingCount in 1..activePendingCount)
        )
    val controlsEnabled = isTopUpEnabled && isLedgerAvailable && !isPendingSlotFull && !isSubmitting
    val normalizedDigits = amountInput.filter { it.isDigit() }
    val parsedAmount = normalizedDigits.toLongOrNull()?.takeIf { it > 0L }
    val activeMethodPolicy = policy?.methodPolicy(selectedMethod)
    val availableBanks = policy
        ?.methodPolicy(TopUpPaymentMethod.MIDTRANS_VA)
        ?.supportedBanks
        ?.takeIf { it.isNotEmpty() }
        ?: VirtualAccountBank.entries

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
            Text(
                text = stringResource(R.string.wallet_topup_section_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (!isTopUpEnabled) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, extendedColors.warning),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.wallet_topup_disabled_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = extendedColors.warning,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else if (isPendingSlotFull) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, extendedColors.warning),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.wallet_pending_slot_full_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { updated ->
                    onAmountChanged(updated.filter { it.isDigit() }.take(9))
                },
                enabled = controlsEnabled,
                label = { Text(text = stringResource(R.string.wallet_amount_field_label)) },
                prefix = {
                    Text(
                        text = stringResource(R.string.wallet_amount_prefix),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                singleLine = true,
                visualTransformation = amountVisualTransformation,
                shape = MaterialTheme.shapes.small,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (controlsEnabled) {
                            onSubmit()
                        }
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            if (policy != null && activeMethodPolicy != null) {
                Text(
                    text = stringResource(
                        R.string.wallet_method_policy_summary_format,
                        LocaleFormatter.formatMoney(
                            amount = activeMethodPolicy.minimumAmount,
                            currencyCode = policy.currency,
                        ),
                        LocaleFormatter.formatMoney(
                            amount = policy.maximumAmount,
                            currencyCode = policy.currency,
                        ),
                        activeMethodPolicy.expiryMinutes,
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = extendedColors.textMuted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WalletTopUpPresets.forEach { (presetValue, labelRes) ->
                    val isSelected = normalizedDigits == presetValue.toString()
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { selected = isSelected }
                            .clickable(
                                enabled = controlsEnabled,
                                role = Role.Button,
                                onClick = { onSelectPresetAmount(presetValue) },
                            ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
            ) {
                val isVa = selectedMethod == TopUpPaymentMethod.MIDTRANS_VA
                val isQris = selectedMethod == TopUpPaymentMethod.MIDTRANS_QRIS

                Surface(
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        bottomStart = 6.dp,
                        topEnd = 0.dp,
                        bottomEnd = 0.dp,
                    ),
                    color = if (isVa) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isVa) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { selected = isVa }
                        .clickable(
                            enabled = controlsEnabled,
                            role = Role.Tab,
                            onClick = { onSelectMethod(TopUpPaymentMethod.MIDTRANS_VA) },
                        ),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_method_va),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isVa) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(
                        topStart = 0.dp,
                        bottomStart = 0.dp,
                        topEnd = 6.dp,
                        bottomEnd = 6.dp,
                    ),
                    color = if (isQris) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isQris) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { selected = isQris }
                        .clickable(
                            enabled = controlsEnabled,
                            role = Role.Tab,
                            onClick = { onSelectMethod(TopUpPaymentMethod.MIDTRANS_QRIS) },
                        ),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_method_qris),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isQris) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }

            if (selectedMethod == TopUpPaymentMethod.MIDTRANS_VA) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableBanks.forEach { bank ->
                        val isSelected = bank == selectedBank
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { selected = isSelected }
                                .clickable(
                                    enabled = controlsEnabled,
                                    role = Role.RadioButton,
                                    onClick = { onSelectBank(bank) },
                                ),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = bank.wireName,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (policy != null && activeMethodPolicy != null && parsedAmount != null) {
                val netAmount = BigDecimal.valueOf(parsedAmount)
                val estimatedFee = activeMethodPolicy.estimateAdminFee(netAmount)
                if (estimatedFee != null) {
                    val totalToPay = netAmount.add(estimatedFee)
                    val feeBasisText = when (activeMethodPolicy.adminFeeType) {
                        TopUpAdminFeeType.FLAT -> stringResource(R.string.wallet_fee_flat_note)
                        TopUpAdminFeeType.PERCENTAGE_BPS_CEIL -> {
                            val percentText = BigDecimal.valueOf(activeMethodPolicy.adminFeeBps.toLong())
                                .movePointLeft(2)
                                .stripTrailingZeros()
                                .toPlainString()
                            stringResource(R.string.wallet_fee_bps_note_format, percentText)
                        }

                        TopUpAdminFeeType.UNKNOWN -> ""
                    }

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
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.wallet_fee_preview_credit_label),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = netAmount,
                                        currencyCode = policy.currency,
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val feeLabel = if (feeBasisText.isNotEmpty()) {
                                    "${stringResource(R.string.wallet_fee_preview_admin_fee_label)} ($feeBasisText)"
                                } else {
                                    stringResource(R.string.wallet_fee_preview_admin_fee_label)
                                }
                                Text(
                                    text = feeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extendedColors.textMuted,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = estimatedFee,
                                        currencyCode = policy.currency,
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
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
                                    text = stringResource(R.string.wallet_fee_preview_total_label),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = LocaleFormatter.formatMoney(
                                        amount = totalToPay,
                                        currencyCode = policy.currency,
                                    ),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                enabled = controlsEnabled,
                shape = MaterialTheme.shapes.small,
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (isSubmitting) {
                        stringResource(R.string.wallet_create_topup_submitting)
                    } else {
                        stringResource(R.string.wallet_create_topup_idle)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Preview(showBackground = true, backgroundColor = 0xFF131210, fontScale = 1.5f)
@Composable
private fun WalletTopUpComposerCardPreview() {
    KinetixTheme {
        WalletTopUpComposerCard(
            amountInput = "100000",
            selectedMethod = TopUpPaymentMethod.MIDTRANS_VA,
            selectedBank = VirtualAccountBank.BCA,
            policy = TopUpPolicy(
                currency = "IDR",
                maximumAmount = BigDecimal("2000000"),
                maximumWalletBalance = BigDecimal("2000000"),
                maximumPendingCount = 1,
                activePendingCount = 0L,
                activePendingReferenceNumber = null,
                methods = persistentMapOf(
                    TopUpPaymentMethod.MIDTRANS_VA to TopUpMethodPolicy(
                        method = TopUpPaymentMethod.MIDTRANS_VA,
                        minimumAmount = BigDecimal("20000"),
                        adminFeeType = TopUpAdminFeeType.FLAT,
                        adminFeeAmount = BigDecimal("4500"),
                        adminFeeBps = 0,
                        expiryMinutes = 120,
                        supportedBanks = persistentListOf(
                            VirtualAccountBank.BCA,
                            VirtualAccountBank.BNI,
                            VirtualAccountBank.BRI,
                        ),
                    ),
                ),
            ),
            activePendingCount = 0,
            isTopUpEnabled = true,
            isLedgerAvailable = true,
            isSubmitting = false,
            onAmountChanged = {},
            onSelectPresetAmount = {},
            onSelectMethod = {},
            onSelectBank = {},
            onSubmit = {},
        )
    }
}
