package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors
import java.math.BigDecimal

@Composable
fun WalletBalanceCard(
    wallet: CustomerWallet,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.wallet_available_balance_label),
                style = MaterialTheme.typography.labelMedium,
                color = extendedColors.textMuted,
            )

            Text(
                text = LocaleFormatter.formatMoney(
                    amount = wallet.availableBalance,
                    currencyCode = wallet.currency,
                ),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (wallet.heldOrPendingBalance.compareTo(BigDecimal.ZERO) > 0) {
                Text(
                    text = stringResource(
                        R.string.wallet_held_balance_format,
                        LocaleFormatter.formatMoney(
                            amount = wallet.heldOrPendingBalance,
                            currencyCode = wallet.currency,
                        ),
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = if (wallet.exists) {
                    stringResource(R.string.wallet_balance_helper)
                } else {
                    stringResource(R.string.wallet_not_funded_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = extendedColors.textMuted,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun WalletBalanceCardPreview() {
    KinetixTheme {
        WalletBalanceCard(
            wallet = CustomerWallet(
                id = 1L,
                ownerPrincipalId = PrincipalId("buyer-preview"),
                exists = true,
                availableBalance = BigDecimal("450000"),
                heldOrPendingBalance = BigDecimal("50000"),
                currency = "IDR",
            ),
        )
    }
}
