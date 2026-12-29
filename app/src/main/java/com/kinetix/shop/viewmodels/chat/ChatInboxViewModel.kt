package com.kinetix.shop.viewmodels.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatConversation
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatRealtimeMarkReadReplyEvent
import com.kinetix.shop.models.chat.ChatRealtimeMessageEvent
import com.kinetix.shop.models.chat.ChatRealtimeReceiptEvent
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.repositories.chat.ChatRepository
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.state.chat.ChatInboxErrorUiState
import com.kinetix.shop.state.chat.ChatInboxLoadedUiState
import com.kinetix.shop.state.chat.ChatInboxLoadingUiState
import com.kinetix.shop.state.chat.ChatInboxUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class ChatInboxViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val sessionExecutionGateway: SessionExecutionGateway,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow<ChatInboxUiState>(ChatInboxLoadingUiState)
    val uiState: StateFlow<ChatInboxUiState> = mutableUiState.asStateFlow()

    private var loadJob: Job? = null
    private var connectionJob: Job? = null
    private var eventsJob: Job? = null

    init {
        loadConversations(isRefresh = false)
    }

    fun onScreenStarted() {
        if (connectionJob?.isActive != true) {
            connectionJob = viewModelScope.launch {
                chatRepository.acquireRealtimeConnection().collect { snapshot ->
                    updateConnectionStatus(snapshot.connectionStatus)
                }
            }
        }
        if (eventsJob?.isActive != true) {
            eventsJob = viewModelScope.launch {
                chatRepository.realtimeEvents.collect { event ->
                    handleRealtimeEvent(event)
                }
            }
        }
    }

    fun onScreenStopped() {
        connectionJob?.cancel()
        connectionJob = null
        eventsJob?.cancel()
        eventsJob = null
    }

    fun refresh() {
        loadConversations(isRefresh = true)
    }

    private fun loadConversations(
        isRefresh: Boolean,
    ) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val current = mutableUiState.value
            if (isRefresh && current is ChatInboxLoadedUiState) {
                mutableUiState.value = current.copy(
                    isRefreshing = true,
                    actionFailure = null,
                )
            } else if (!isRefresh) {
                mutableUiState.value = ChatInboxLoadingUiState
            }

            when (val result = chatRepository.listConversations()) {
                is Ok -> {
                    val liveStatus = chatRepository.connectionStatus.value.connectionStatus
                    mutableUiState.value = ChatInboxLoadedUiState(
                        conversations = result.value,
                        connectionStatus = liveStatus,
                        isRefreshing = false,
                        actionFailure = null,
                    )
                }
                is Err -> {
                    val latest = mutableUiState.value
                    if (latest is ChatInboxLoadedUiState) {
                        mutableUiState.value = latest.copy(
                            isRefreshing = false,
                            actionFailure = result.failure,
                        )
                    } else {
                        mutableUiState.value = ChatInboxErrorUiState(result.failure)
                    }
                }
            }
        }
    }

    private fun updateConnectionStatus(
        status: ChatConnectionStatus,
    ) {
        val current = mutableUiState.value as? ChatInboxLoadedUiState ?: return
        mutableUiState.value = current.copy(connectionStatus = status)
    }

    private fun handleRealtimeEvent(
        event: ChatRealtimeEvent,
    ) {
        val current = mutableUiState.value as? ChatInboxLoadedUiState ?: return
        val myPrincipal = currentPrincipalId()
        when (event) {
            is ChatRealtimeMessageEvent -> {
                val message = event.message
                val existingIndex = current.conversations.indexOfFirst { it.id == message.conversationId }
                if (existingIndex < 0) {
                    loadConversations(isRefresh = true)
                    return
                }
                val isFromOther = myPrincipal == null || message.sender != myPrincipal
                val updatedList = current.conversations.toMutableList()
                val existing = updatedList[existingIndex]
                val updatedItem = existing.copy(
                    unreadCount = if (isFromOther) existing.unreadCount + 1L else existing.unreadCount,
                    counterpartOnline = isFromOther || existing.counterpartOnline,
                )
                updatedList.removeAt(existingIndex)
                updatedList.add(0, updatedItem)
                mutableUiState.value = current.copy(
                    conversations = updatedList.toImmutableList(),
                )
            }
            is ChatRealtimeReceiptEvent -> {
                val readState = event.receipt.readState
                val unread = event.receipt.readerUnreadCount ?: return
                if (myPrincipal != null && readState.reader != myPrincipal) {
                    return
                }
                val updatedList = current.conversations.map { item ->
                    if (item.id == readState.conversationId) {
                        item.copy(
                            unreadCount = unread.coerceAtLeast(0L),
                            lastReadMessageId = readState.lastReadMessageId,
                        )
                    } else {
                        item
                    }
                }
                mutableUiState.value = current.copy(
                    conversations = updatedList.toImmutableList(),
                )
            }
            is ChatRealtimeMarkReadReplyEvent -> {
                val readState = event.reply.readState ?: return
                val updatedList = current.conversations.map { item ->
                    if (item.id == readState.conversationId) {
                        item.copy(
                            unreadCount = event.reply.unreadCount.coerceAtLeast(0L),
                            lastReadMessageId = readState.lastReadMessageId,
                        )
                    } else {
                        item
                    }
                }
                mutableUiState.value = current.copy(
                    conversations = updatedList.toImmutableList(),
                )
            }
            else -> Unit
        }
    }

    private fun currentPrincipalId(): PrincipalId? {
        return (sessionExecutionGateway.sessionState.value as? SessionSignedIn)?.session?.principalId
    }
}
