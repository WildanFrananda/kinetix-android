package com.kinetix.shop.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.ui.theme.KinetixTheme

@Composable
fun StarRatingRow(
    rating: Int,
    interactive: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelectRating: ((Int) -> Unit)? = null,
) {
    if (interactive) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (star in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING) {
                    val isSelected = star <= rating
                    val starDescription = pluralStringResource(
                        R.plurals.review_star_option_accessibility_format,
                        star,
                        star,
                        NetworkPolicy.MAX_REVIEW_RATING,
                    )
                    IconButton(
                        enabled = enabled,
                        onClick = { onSelectRating?.invoke(star) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isSelected) {
                                    R.drawable.ic_star_filled
                                } else {
                                    R.drawable.ic_star_outline
                                }
                            ),
                            contentDescription = starDescription,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            if (rating in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING) {
                Text(
                    text = stringResource(
                        R.string.review_rating_ratio_spaced_format,
                        rating,
                        NetworkPolicy.MAX_REVIEW_RATING,
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    } else {
        val summaryDescription = pluralStringResource(
            R.plurals.review_rating_summary_accessibility_format,
            rating,
            rating,
            NetworkPolicy.MAX_REVIEW_RATING,
        )
        Row(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = summaryDescription
            },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (star in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING) {
                val isSelected = star <= rating
                Icon(
                    painter = painterResource(
                        if (isSelected) {
                            R.drawable.ic_star_filled
                        } else {
                            R.drawable.ic_star_outline
                        }
                    ),
                    contentDescription = null,
                    tint = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = stringResource(
                    R.string.review_rating_ratio_compact_format,
                    rating,
                    NetworkPolicy.MAX_REVIEW_RATING,
                ),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun StarRatingRowInteractivePreview() {
    KinetixTheme {
        StarRatingRow(
            rating = 4,
            interactive = true,
            enabled = true,
            onSelectRating = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun StarRatingRowSummaryPreview() {
    KinetixTheme {
        StarRatingRow(
            rating = 5,
            interactive = false,
            enabled = false,
        )
    }
}
