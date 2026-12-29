package com.kinetix.shop.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.chat.ChatOutgoingStatus
import com.kinetix.shop.models.chat.ChatTimelineItem
import com.kinetix.shop.ui.theme.LocalKinetixColors

@Composable
fun ChatMessageBubble(
    item: ChatTimelineItem,
    onRetryFailed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalKinetixColors.current
    val isMine = item.isFromCurrentUser
    val bubbleContainer = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val bubbleBorder = when {
        isMine && item.outgoingStatus == ChatOutgoingStatus.FAILED -> MaterialTheme.colorScheme.error
        isMine -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val formattedTime = LocaleFormatter.formatEpochMillisTime(item.sentAtEpochMillis)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = bubbleContainer,
            border = BorderStroke(1.dp, bubbleBorder),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Text(
                text = item.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isMine && item.outgoingStatus != null) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when (item.outgoingStatus) {
                    ChatOutgoingStatus.SENDING -> {
                        Text(
                            text = stringResource(R.string.chat_message_status_sending),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ChatOutgoingStatus.SENT -> {
                        Text(
                            text = stringResource(R.string.chat_message_status_sent),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ChatOutgoingStatus.READ -> {
                        Text(
                            text = stringResource(R.string.chat_message_status_read),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = extendedColors.success,
                        )
                    }
                    ChatOutgoingStatus.FAILED -> {
                        Text(
                            text = stringResource(R.string.chat_message_status_failed_retry),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable {
                                onRetryFailed(item.clientMsgId)
                            },
                        )
                    }
                }
            }
        }
    }
}
