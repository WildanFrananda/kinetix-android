package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.state.review.ReviewDraftState
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun ReviewCardComposer(
    title: String,
    subtitle: String?,
    submitButtonLabel: String,
    record: SubmittedReviewRecord?,
    draft: ReviewDraftState,
    onSelectRating: (Int) -> Unit,
    onCommentChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onViewProof: ((String) -> Unit)? = null,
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = extendedColors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (record != null) {
                    val (badgeTextRes, badgeColor) = when (record.syncStatus) {
                        ReviewSyncStatus.CONFIRMED ->
                            R.string.review_status_confirmed_badge to extendedColors.success
                        ReviewSyncStatus.QUEUED ->
                            R.string.review_status_queued_badge to extendedColors.warning
                        ReviewSyncStatus.FAILED_PERMANENT ->
                            R.string.review_status_failed_badge to MaterialTheme.colorScheme.error
                    }
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, badgeColor),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(badgeTextRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            when (record?.syncStatus) {
                ReviewSyncStatus.CONFIRMED -> {
                    StarRatingRow(
                        rating = record.rating,
                        interactive = false,
                        enabled = false,
                    )

                    val savedComment = record.comment?.takeIf { it.isNotBlank() }
                    if (savedComment != null) {
                        Text(
                            text = savedComment,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val reviewIdValue = record.reviewId?.value
                    if (!reviewIdValue.isNullOrBlank()) {
                        val compactId = if (reviewIdValue.length > 16) {
                            "${reviewIdValue.take(8)}…${reviewIdValue.takeLast(4)}"
                        } else {
                            reviewIdValue
                        }
                        Text(
                            text = stringResource(
                                R.string.review_receipt_id_format,
                                compactId,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = extendedColors.textMuted,
                        )

                        if (onViewProof != null) {
                            OutlinedButton(
                                onClick = { onViewProof(reviewIdValue) },
                                shape = MaterialTheme.shapes.extraSmall,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.review_view_proof_action),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                ReviewSyncStatus.QUEUED -> {
                    StarRatingRow(
                        rating = record.rating,
                        interactive = false,
                        enabled = false,
                    )

                    val savedComment = record.comment?.takeIf { it.isNotBlank() }
                    if (savedComment != null) {
                        Text(
                            text = savedComment,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = stringResource(R.string.review_status_queued_helper),
                        style = MaterialTheme.typography.labelSmall,
                        color = extendedColors.textMuted,
                    )
                }

                ReviewSyncStatus.FAILED_PERMANENT,
                null -> {
                    if (record?.syncStatus == ReviewSyncStatus.FAILED_PERMANENT) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.review_status_failed_helper),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    StarRatingRow(
                        rating = draft.rating,
                        interactive = true,
                        enabled = !draft.isSubmitting,
                        onSelectRating = onSelectRating,
                    )

                    OutlinedTextField(
                        value = draft.comment,
                        onValueChange = onCommentChanged,
                        enabled = !draft.isSubmitting,
                        minLines = 2,
                        maxLines = 4,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.review_comment_placeholder),
                                style = MaterialTheme.typography.bodySmall,
                                color = extendedColors.textMuted,
                            )
                        },
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.review_comment_counter_format,
                                        draft.comment.length,
                                        NetworkPolicy.MAX_REVIEW_COMMENT_LENGTH,
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = extendedColors.textMuted,
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        shape = MaterialTheme.shapes.extraSmall,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val draftError = draft.error
                    if (draftError != null) {
                        ErrorBannerBlock(
                            failure = draftError,
                            onRetry = null,
                        )
                    }

                    Button(
                        enabled = !draft.isSubmitting &&
                            draft.rating in NetworkPolicy.MIN_REVIEW_RATING..NetworkPolicy.MAX_REVIEW_RATING,
                        onClick = onSubmit,
                        shape = MaterialTheme.shapes.extraSmall,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (draft.isSubmitting) {
                                stringResource(R.string.review_submitting_label)
                            } else {
                                submitButtonLabel
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun ReviewCardComposerDraftPreview() {
    KinetixTheme {
        ReviewCardComposer(
            title = "Mechanical Keyboard RGB TKL",
            subtitle = "ELC-KB-RGB-TKL01",
            submitButtonLabel = "Submit Product Review",
            record = null,
            draft = ReviewDraftState(rating = 4, comment = "Great build quality"),
            onSelectRating = {},
            onCommentChanged = {},
            onSubmit = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun ReviewCardComposerConfirmedPreview() {
    KinetixTheme {
        ReviewCardComposer(
            title = "Delivery Courier",
            subtitle = null,
            submitButtonLabel = "Submit Courier Rating",
            record = SubmittedReviewRecord(
                targetKey = "buyer-1:DRIVER:order-1",
                principalId = PrincipalId("buyer-1"),
                orderId = OrderId("019a0000-0000-7000-8000-000000000001"),
                targetType = ReviewTargetType.DRIVER_RATING,
                productSku = ProductSku("ELC-KB-RGB-TKL01"),
                reviewId = ReviewId("01a1be0c-6f2d-7c3a-9b1e-4d5f6a7b9f56"),
                rating = 5,
                comment = "Arrived on time",
                syncStatus = ReviewSyncStatus.CONFIRMED,
                lastErrorCode = null,
                createdAtEpochSeconds = 1_700_000_000L,
                updatedAtEpochSeconds = 1_700_000_000L,
            ),
            draft = ReviewDraftState(rating = 5),
            onSelectRating = {},
            onCommentChanged = {},
            onSubmit = {},
        )
    }
}
