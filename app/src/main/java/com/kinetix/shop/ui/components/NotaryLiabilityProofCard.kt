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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.notary.LiabilityProofDocument
import com.kinetix.shop.models.notary.NotaryAccountKind
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun NotaryLiabilityProofCard(
    document: LiabilityProofDocument,
    isExporting: Boolean,
    onExportJson: () -> Unit,
    onCopyRawJson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val kindLabelRes = when (document.accountKind) {
        NotaryAccountKind.CUSTOMER_BALANCE -> R.string.notary_account_customer_balance
        NotaryAccountKind.MERCHANT_AVAILABLE -> R.string.notary_account_merchant_available
        NotaryAccountKind.MERCHANT_PENDING_ESCROW -> R.string.notary_account_merchant_escrow
        NotaryAccountKind.DRIVER_AVAILABLE -> R.string.notary_account_driver_available
        NotaryAccountKind.DRIVER_PENDING_ESCROW -> R.string.notary_account_driver_escrow
        NotaryAccountKind.SUSPENSE_AVAILABLE,
        NotaryAccountKind.SUSPENSE_PENDING_ESCROW -> R.string.notary_account_suspense
        NotaryAccountKind.UNKNOWN -> R.string.notary_account_unknown
    }
    val compactFormat = document.format.removePrefix("kinetix.notary.")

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(kindLabelRes),
                    style = MaterialTheme.typography.titleMedium.copy(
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
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = compactFormat,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = LocaleFormatter.formatMinorMoney(
                        amountMinorString = document.amountMinor,
                        currencyCode = "IDR",
                    ),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.notary_leaf_siblings_format,
                        document.siblingCount,
                        document.leafIndex,
                        document.siblingCount,
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = extendedColors.textMuted,
                )
            }

            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.notary_meta_sha256),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = LocaleFormatter.formatCompactHex(
                                value = document.rawBytes.sha256Hex,
                                prefixLength = 8,
                                suffixLength = 6,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.notary_meta_raw_payload),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = pluralStringResource(
                                R.plurals.notary_raw_payload_format,
                                document.rawBytes.size,
                                document.rawBytes.size,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = !isExporting,
                    onClick = onExportJson,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.notary_export_json_action),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    enabled = !isExporting,
                    onClick = onCopyRawJson,
                    shape = MaterialTheme.shapes.extraSmall,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.notary_copy_json_action),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun NotaryLiabilityProofCardPreview() {
    KinetixTheme {
        NotaryLiabilityProofCard(
            document = LiabilityProofDocument(
                format = "kinetix.notary.inclusion.v2",
                scheme = 2,
                epoch = "190",
                chainId = "84532",
                ledgerAddress = "0x1111111111111111111111111111111111111111",
                commitment = "0x428d2e2de626d9b0020271e5155f1c67ecaf791e3b4f93a97fc803d3589ee152",
                amountMinor = "15000000",
                leafIndex = "5",
                siblingCount = 3,
                accountKind = NotaryAccountKind.CUSTOMER_BALANCE,
                accountHolder = "0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f",
                hasCourtStatement = true,
                suggestedFileName = "kinetix-liability-epoch-190-customer_balance-leaf-5.json",
                rawBytes = RawProofBytes(
                    bytes = """{"format":"kinetix.notary.inclusion.v2"}""".toByteArray(),
                    sha256Hex = "a94f21c038472930129384756102938475610293847561029384756108e12b4",
                ),
            ),
            isExporting = false,
            onExportJson = {},
            onCopyRawJson = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
