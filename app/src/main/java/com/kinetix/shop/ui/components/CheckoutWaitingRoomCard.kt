package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun CheckoutWaitingRoomCard(
    status: WaitingRoomStatus,
    countdownSeconds: Int?,
    onCheckNow: () -> Unit,
    onLeaveQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, extendedColors.info),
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
            Text(
                text = stringResource(R.string.checkout_waiting_room_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = extendedColors.info,
            )

            val position = status.position
            val totalQueued = status.totalQueued
            Text(
                text = if (position != null && totalQueued != null && totalQueued > 0) {
                    stringResource(
                        R.string.checkout_waiting_room_position_format,
                        position,
                        totalQueued,
                    )
                } else {
                    stringResource(R.string.checkout_waiting_room_generic_body)
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (countdownSeconds != null && countdownSeconds > 0) {
                Text(
                    text = stringResource(
                        R.string.checkout_waiting_room_countdown_format,
                        countdownSeconds,
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = extendedColors.textMuted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onCheckNow,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.checkout_waiting_room_check_now),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = onLeaveQueue,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.checkout_waiting_room_leave),
                        color = extendedColors.textMuted,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF131210)
@Composable
private fun CheckoutWaitingRoomCardPreview() {
    KinetixTheme {
        CheckoutWaitingRoomCard(
            status = WaitingRoomStatus(
                active = true,
                admitted = false,
                position = 4,
                ahead = 3,
                totalQueued = 18,
                pollAfterSeconds = 5,
                expiresInSeconds = 120,
            ),
            countdownSeconds = 4,
            onCheckNow = {},
            onLeaveQueue = {},
        )
    }
}
