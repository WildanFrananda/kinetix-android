package com.kinetix.shop.ui.screens.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.state.chat.ChatThreadErrorUiState
import com.kinetix.shop.state.chat.ChatThreadLoadedUiState
import com.kinetix.shop.state.chat.ChatThreadLoadingUiState
import com.kinetix.shop.ui.components.ChatConnectionBadge
import com.kinetix.shop.ui.components.ChatMessageBubble
import com.kinetix.shop.ui.components.ChatThreadSkeleton
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.FailureMessageMapper
import com.kinetix.shop.ui.theme.LocalKinetixColors
import com.kinetix.shop.viewmodels.chat.ChatThreadViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    viewModel: ChatThreadViewModel,
    modifier: Modifier = Modifier,
    onStartVoiceCall: (String, String, String, String) -> Unit = { _, _, _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extendedColors = LocalKinetixColors.current
    val listState = rememberLazyListState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        when (val current = state) {
            is ChatThreadLoadingUiState -> {
                ChatThreadSkeleton(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            is ChatThreadErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }

            is ChatThreadLoadedUiState -> {
                val lastItemKey = current.items.lastOrNull()?.localKey
                LaunchedEffect(lastItemKey) {
                    if (current.items.isNotEmpty() && !current.isLoadingEarlier) {
                        val lastIndex = listState.layoutInfo.totalItemsCount - 1
                        if (lastIndex >= 0) {
                            listState.animateScrollToItem(lastIndex)
                        }
                    }
                }

                val roleLabelRes = when (current.counterpartRole) {
                    ChatCounterpartRole.SELLER -> R.string.chat_role_seller
                    ChatCounterpartRole.COURIER -> R.string.chat_role_courier
                    ChatCounterpartRole.PARTICIPANT -> R.string.chat_role_participant
                }
                val compactCounterpart = LocaleFormatter.formatCompactHex(
                    value = current.counterpartPrincipalId.value,
                    prefixLength = 8,
                    suffixLength = 4,
                )

                Column(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                ) {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(roleLabelRes),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                    if (compactCounterpart.isNotBlank()) {
                                        Text(
                                            text = compactCounterpart,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                if (current.counterpartOnline) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = extendedColors.successContainer,
                                        border = BorderStroke(1.dp, extendedColors.success),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.chat_presence_online),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = extendedColors.success,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                } else {
                                    ChatConnectionBadge(status = current.connectionStatus)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val orderNumber = current.orderNumber?.value
                                if (!orderNumber.isNullOrBlank()) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text(
                                            text = orderNumber,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(R.string.chat_direct_conversation_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (current.counterpartOnline) {
                                    ChatConnectionBadge(status = current.connectionStatus)
                                }
                            }

                            val orderNumberValue = current.orderNumber?.value?.takeIf { it.isNotBlank() }
                            if (orderNumberValue != null) {
                                OutlinedButton(
                                    onClick = {
                                        onStartVoiceCall(
                                            current.conversationId.value,
                                            current.counterpartPrincipalId.value,
                                            orderNumberValue,
                                            current.counterpartRole.name,
                                        )
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_call),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.chat_start_voice_call_action),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    PullToRefreshBox(
                        isRefreshing = current.isRefreshing,
                        onRefresh = { viewModel.refresh() },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val actionFailure = current.actionFailure
                            if (actionFailure != null) {
                                item(key = "thread_action_failure") {
                                    ErrorBannerBlock(
                                        failure = actionFailure,
                                        onRetry = { viewModel.refresh() },
                                    )
                                }
                            }

                            if (current.nextBefore != null) {
                                item(key = "load_earlier") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.loadEarlierMessages() },
                                            enabled = !current.isLoadingEarlier,
                                            shape = MaterialTheme.shapes.small,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.heightIn(min = 40.dp),
                                        ) {
                                            Text(
                                                text = if (current.isLoadingEarlier) {
                                                    stringResource(R.string.chat_loading_earlier_label)
                                                } else {
                                                    stringResource(R.string.chat_load_earlier_action)
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            if (current.items.isEmpty()) {
                                item(key = "thread_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.chat_thread_empty_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            } else {
                                items(
                                    items = current.items,
                                    key = { it.localKey },
                                ) { item ->
                                    ChatMessageBubble(
                                        item = item,
                                        onRetryFailed = { clientMsgId ->
                                            viewModel.retryFailedMessage(clientMsgId)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )

                            val validationFailure = current.validationFailure
                            if (validationFailure != null) {
                                Text(
                                    text = FailureMessageMapper.resolve(validationFailure),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                OutlinedTextField(
                                    value = current.draftMessage,
                                    onValueChange = { viewModel.onDraftChanged(it) },
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.chat_composer_placeholder),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    maxLines = 4,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Default,
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.background,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )

                                Button(
                                    onClick = { viewModel.sendDraftMessage() },
                                    enabled = current.draftMessage.isNotBlank() && !current.isSending,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.heightIn(min = 52.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.chat_send_action),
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
        }
    }
}
