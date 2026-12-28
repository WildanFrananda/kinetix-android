package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.ui.theme.KinetixPalette

@Composable
fun TrackingConnectionBadge(
    status: TrackingConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val (labelRes, color) = when (status) {
        TrackingConnectionStatus.TRACKING_LIVE ->
            R.string.tracking_status_live to KinetixPalette.SuccessMint
        TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION ->
            R.string.tracking_status_subscribed_waiting to KinetixPalette.InfoBlue
        TrackingConnectionStatus.CONNECTING,
        TrackingConnectionStatus.SUBSCRIBING ->
            R.string.tracking_status_connecting to KinetixPalette.WarningAmber
        TrackingConnectionStatus.RECONNECTING ->
            R.string.tracking_status_reconnecting to KinetixPalette.WarningAmber
        TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE ->
            R.string.tracking_status_inactive_order to KinetixPalette.TextMuted
        TrackingConnectionStatus.DISABLED_BY_SERVER ->
            R.string.tracking_status_disabled to KinetixPalette.WarningAmber
        TrackingConnectionStatus.FAILED ->
            R.string.tracking_status_failed to KinetixPalette.DangerRed
        TrackingConnectionStatus.DISCONNECTED ->
            R.string.tracking_status_disconnected to KinetixPalette.TextMuted
    }

    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        border = BorderStroke(1.dp, color),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = color,
            )
        }
    }
}
