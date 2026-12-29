package com.kinetix.shop.state.chat

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatConversation
import kotlinx.collections.immutable.ImmutableList

data class ChatInboxLoadedUiState(
    val conversations: ImmutableList<ChatConversation>,
    val connectionStatus: ChatConnectionStatus,
    val isRefreshing: Boolean = false,
    val actionFailure: Failure? = null,
) : ChatInboxUiState
