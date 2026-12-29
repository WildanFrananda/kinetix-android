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
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun ChatConnectionBadge(
    status: ChatConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val labelRes = when (status) {
        ChatConnectionStatus.LIVE -> R.string.chat_status_live
        ChatConnectionStatus.CONNECTING -> R.string.chat_status_connecting
        ChatConnectionStatus.RECONNECTING -> R.string.chat_status_reconnecting
        ChatConnectionStatus.DISCONNECTED -> R.string.chat_status_offline
    }
    val containerColor = when (status) {
        ChatConnectionStatus.LIVE -> extendedColors.successContainer
        ChatConnectionStatus.CONNECTING -> extendedColors.infoContainer
        ChatConnectionStatus.RECONNECTING -> extendedColors.warningContainer
        ChatConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when (status) {
        ChatConnectionStatus.LIVE -> extendedColors.success
        ChatConnectionStatus.CONNECTING -> extendedColors.info
        ChatConnectionStatus.RECONNECTING -> extendedColors.warning
        ChatConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when (status) {
        ChatConnectionStatus.LIVE -> extendedColors.success
        ChatConnectionStatus.CONNECTING -> extendedColors.info
        ChatConnectionStatus.RECONNECTING -> extendedColors.warning
        ChatConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(contentColor),
            )
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = contentColor,
            )
        }
    }
}
