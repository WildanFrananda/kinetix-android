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
import com.kinetix.shop.models.notary.EvidenceProofDocument
import com.kinetix.shop.models.notary.NotaryEvidenceStream
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun NotaryEvidenceProofCard(
    document: EvidenceProofDocument,
    isExporting: Boolean,
    onExportJson: () -> Unit,
    onCopyRawJson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val streamTitleRes = when (document.stream) {
        NotaryEvidenceStream.ORDER_LIFECYCLE -> R.string.notary_stream_order_lifecycle
        NotaryEvidenceStream.DELIVERY -> R.string.notary_stream_delivery
        NotaryEvidenceStream.REVIEW -> R.string.notary_stream_review
        NotaryEvidenceStream.UNKNOWN -> R.string.notary_stream_unknown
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
                    text = stringResource(streamTitleRes),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.notary_evidence_batch_format,
                            document.batchNumber,
                        ),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val ratingValue = document.rating
                    if (ratingValue != null) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.notary_review_rating_format,
                                ratingValue,
                                ratingValue,
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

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

                val occurredIso = document.occurredAtIso
                if (!occurredIso.isNullOrBlank()) {
                    Text(
                        text = LocaleFormatter.formatIsoTimestamp(occurredIso),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = extendedColors.textMuted,
                    )
                }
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
                            text = stringResource(R.string.notary_meta_chain_id),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = document.chainId,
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
                            text = stringResource(R.string.notary_meta_registry),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = LocaleFormatter.formatCompactHex(
                                value = document.registryAddress,
                                prefixLength = 6,
                                suffixLength = 4,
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
                            text = stringResource(R.string.notary_meta_digest),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = LocaleFormatter.formatCompactHex(
                                value = document.batchDigest,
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
                            text = stringResource(R.string.notary_meta_batch_closed),
                            style = MaterialTheme.typography.labelSmall,
                            color = extendedColors.textMuted,
                        )
                        Text(
                            text = LocaleFormatter.formatEpochSecondsTimestamp(
                                document.batchClosedAtEpochSeconds,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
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
private fun NotaryEvidenceProofCardPreview() {
    KinetixTheme {
        NotaryEvidenceProofCard(
            document = EvidenceProofDocument(
                format = "kinetix.notary.evidence.v1",
                scheme = 1,
                chainId = "84532",
                registryAddress = "0x4444444444444444444444444444444444444444",
                stream = NotaryEvidenceStream.DELIVERY,
                batchNumber = "17",
                batchDigest = "0xffd5f411ab71b784afc3cfdc0b7f194ebcba97f0ee29855d52beeadfcbdedaa9",
                batchClosedAtEpochSeconds = "1792627200",
                leafIndex = "1",
                siblingCount = 2,
                transactionId = "88214",
                sequence = "0",
                orderNumber = "ORD-20261021-3F9A1C7B",
                reviewId = null,
                rating = null,
                occurredAtIso = "2026-10-21T09:42:07.305118Z",
                suggestedFileName = "kinetix-order-ORD-20261021-3F9A1C7B-delivery-b17-leaf-1.json",
                rawBytes = RawProofBytes(
                    bytes = """{"format":"kinetix.notary.evidence.v1"}""".toByteArray(),
                    sha256Hex = "b254fb19430e5a4a1264003482e76e836d5cd534e7f70041c97fb7bb24aeae34",
                ),
            ),
            isExporting = false,
            onExportJson = {},
            onCopyRawJson = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
