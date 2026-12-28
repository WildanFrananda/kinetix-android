package com.kinetix.shop.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kinetix.shop.R
import java.util.Locale

object ShippingTierLabel {
    @Composable
    fun resolve(
        tierCode: String,
    ): String {
        return when (tierCode.trim().uppercase(Locale.ROOT)) {
            "KINETIX_REGULAR" -> stringResource(R.string.checkout_shipping_tier_regular)
            "KINETIX_SAMEDAY" -> stringResource(R.string.checkout_shipping_tier_sameday)
            "KINETIX_INSTANT" -> stringResource(R.string.checkout_shipping_tier_instant)
            "KINETIX_CARGO" -> stringResource(R.string.checkout_shipping_tier_cargo)
            else -> tierCode
                .trim()
                .removePrefix("KINETIX_")
                .replace('_', ' ')
                .lowercase(Locale.ROOT)
                .replaceFirstChar { ch -> ch.titlecase(Locale.ROOT) }
        }
    }
}
