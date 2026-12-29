package com.kinetix.shop.state.chat

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.models.chat.ChatTimelineItem
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import kotlinx.collections.immutable.ImmutableList

data class ChatThreadLoadedUiState(
    val conversationId: ConversationId,
    val counterpartPrincipalId: PrincipalId,
    val counterpartRole: ChatCounterpartRole,
    val orderNumber: OrderNumber?,
    val counterpartOnline: Boolean,
    val connectionStatus: ChatConnectionStatus,
    val items: ImmutableList<ChatTimelineItem>,
    val nextBefore: MessageId?,
    val isLoadingEarlier: Boolean = false,
    val isRefreshing: Boolean = false,
    val draftMessage: String = "",
    val isSending: Boolean = false,
    val validationFailure: Failure? = null,
    val actionFailure: Failure? = null,
) : ChatThreadUiState
