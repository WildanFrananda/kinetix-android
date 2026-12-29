package com.kinetix.shop.viewmodels.chat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatCounterpartRole
import com.kinetix.shop.models.chat.ChatMessage
import com.kinetix.shop.models.chat.ChatOutgoingStatus
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatRealtimeMessageEvent
import com.kinetix.shop.models.chat.ChatRealtimeReceiptEvent
import com.kinetix.shop.models.chat.ChatRealtimeSendReplyEvent
import com.kinetix.shop.models.chat.ChatTimelineItem
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.repositories.chat.ChatRepository
import com.kinetix.shop.services.chat.ChatInputValidator
import com.kinetix.shop.services.chat.CommunicationErrorClassifier
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.state.chat.ChatThreadErrorUiState
import com.kinetix.shop.state.chat.ChatThreadLoadedUiState
import com.kinetix.shop.state.chat.ChatThreadLoadingUiState
import com.kinetix.shop.state.chat.ChatThreadUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class ChatThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatRepository: ChatRepository,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val inputValidator: ChatInputValidator,
    private val errorClassifier: CommunicationErrorClassifier,
    private val requestIdGenerator: RequestIdGenerator,
    private val clock: Clock,
) : ViewModel() {
    private val initialConversationIdRaw: String = savedStateHandle.get<String>("conversationId").orEmpty()
    private val initialCounterpartRaw: String = savedStateHandle.get<String>("counterpartPrincipalId").orEmpty()
    private val initialOrderNumberRaw: String? = savedStateHandle.get<String>("orderNumber")
    private val initialCounterpartOnline: Boolean = savedStateHandle.get<Boolean>("counterpartOnline") ?: false
    private val resolvedRole: ChatCounterpartRole = parseRole(
        savedStateHandle.get<String>("counterpartRole").orEmpty(),
    )

    private val mutableUiState = MutableStateFlow<ChatThreadUiState>(ChatThreadLoadingUiState)
    val uiState: StateFlow<ChatThreadUiState> = mutableUiState.asStateFlow()

    private var initialLoadJob: Job? = null
    private var earlierLoadJob: Job? = null
    private var connectionJob: Job? = null
    private var eventsJob: Job? = null
    private var activeConversationId: ConversationId? = initialConversationIdRaw
        .trim()
        .takeIf { it.isNotEmpty() }
        ?.let(::ConversationId)
    private var lastMarkedReadMessageId: MessageId? = null
    private var counterpartLastReadMessageId: MessageId? = null

    init {
        loadThread(isRefresh = false)
    }

    fun onScreenStarted() {
        if (connectionJob?.isActive != true) {
            connectionJob = viewModelScope.launch {
                chatRepository.acquireRealtimeConnection().collect { snapshot ->
                    val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return@collect
                    mutableUiState.value = current.copy(
                        connectionStatus = snapshot.connectionStatus,
                    )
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
        loadThread(isRefresh = true)
    }

    fun onDraftChanged(
        newValue: String,
    ) {
        val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return
        mutableUiState.value = current.copy(
            draftMessage = newValue,
            validationFailure = null,
            actionFailure = null,
        )
    }

    fun loadEarlierMessages() {
        val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return
        val cursor = current.nextBefore ?: return
        if (current.isLoadingEarlier || earlierLoadJob?.isActive == true) {
            return
        }
        earlierLoadJob = viewModelScope.launch {
            mutableUiState.value = current.copy(
                isLoadingEarlier = true,
                actionFailure = null,
            )
            when (val result = chatRepository.listMessages(
                conversationId = current.conversationId,
                before = cursor,
            )) {
                is Ok -> {
                    val latest = mutableUiState.value as? ChatThreadLoadedUiState ?: return@launch
                    val myPrincipal = currentPrincipalId()
                    val existingServerIds = latest.items.mapNotNull { it.serverMessageId }.toSet()
                    val prepended = result.value.messages
                        .filter { msg -> msg.id !in existingServerIds }
                        .map { msg -> toTimelineItem(msg, myPrincipal) }
                    val merged = applyCounterpartReadStatus(prepended + latest.items)
                    val updatedNextBefore = if (result.value.messages.isEmpty()) {
                        null
                    } else {
                        result.value.nextBefore
                    }
                    mutableUiState.value = latest.copy(
                        items = merged.toImmutableList(),
                        nextBefore = updatedNextBefore,
                        isLoadingEarlier = false,
                        actionFailure = null,
                    )
                }
                is Err -> {
                    val latest = mutableUiState.value as? ChatThreadLoadedUiState ?: return@launch
                    mutableUiState.value = latest.copy(
                        isLoadingEarlier = false,
                        actionFailure = result.failure,
                    )
                }
            }
        }
    }

    fun sendDraftMessage() {
        val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return
        val myPrincipal = currentPrincipalId()
        if (myPrincipal == null) {
            mutableUiState.value = current.copy(
                actionFailure = UnauthorizedFailure(code = "NOT_SIGNED_IN"),
            )
            return
        }

        val validatedBody = when (val check = inputValidator.validateMessageBody(current.draftMessage)) {
            is Ok -> check.value
            is Err -> {
                mutableUiState.value = current.copy(
                    validationFailure = check.failure,
                )
                return
            }
        }

        val clientMsgId = requestIdGenerator.newRequestId()
        val optimisticItem = ChatTimelineItem(
            localKey = clientMsgId,
            serverMessageId = null,
            clientMsgId = clientMsgId,
            sender = myPrincipal,
            isFromCurrentUser = true,
            body = validatedBody,
            sentAtEpochMillis = clock.nowEpochMillis(),
            outgoingStatus = ChatOutgoingStatus.SENDING,
        )

        mutableUiState.value = current.copy(
            items = (current.items + optimisticItem).toImmutableList(),
            draftMessage = "",
            isSending = true,
            validationFailure = null,
            actionFailure = null,
        )

        executeSend(
            conversationId = current.conversationId,
            body = validatedBody,
            clientMsgId = clientMsgId,
        )
    }

    fun retryFailedMessage(
        clientMsgId: String,
    ) {
        val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return
        val target = current.items.firstOrNull { item ->
            item.clientMsgId == clientMsgId && item.outgoingStatus == ChatOutgoingStatus.FAILED
        } ?: return

        val updatedItems = current.items.map { item ->
            if (item.clientMsgId == clientMsgId) {
                item.copy(
                    outgoingStatus = ChatOutgoingStatus.SENDING,
                    failureCode = null,
                )
            } else {
                item
            }
        }
        mutableUiState.value = current.copy(
            items = updatedItems.toImmutableList(),
            isSending = true,
            actionFailure = null,
        )

        executeSend(
            conversationId = current.conversationId,
            body = target.body,
            clientMsgId = target.clientMsgId,
        )
    }

    private fun executeSend(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ) {
        viewModelScope.launch {
            when (val result = chatRepository.sendMessage(
                conversationId = conversationId,
                body = body,
                clientMsgId = clientMsgId,
            )) {
                is Ok -> {
                    val serverMessage = result.value.message
                    val latest = mutableUiState.value as? ChatThreadLoadedUiState ?: return@launch
                    val updatedItems = if (serverMessage != null) {
                        reconcileServerMessage(
                            existing = latest.items,
                            incoming = serverMessage,
                            myPrincipal = currentPrincipalId(),
                        )
                    } else {
                        latest.items.map { item ->
                            if (item.clientMsgId == clientMsgId) {
                                item.copy(
                                    outgoingStatus = if (item.outgoingStatus == ChatOutgoingStatus.READ) {
                                        ChatOutgoingStatus.READ
                                    } else {
                                        ChatOutgoingStatus.SENT
                                    },
                                    failureCode = null,
                                )
                            } else {
                                item
                            }
                        }
                    }
                    mutableUiState.value = latest.copy(
                        items = applyCounterpartReadStatus(updatedItems).toImmutableList(),
                        isSending = false,
                        actionFailure = null,
                    )
                }
                is Err -> {
                    val latest = mutableUiState.value as? ChatThreadLoadedUiState ?: return@launch
                    val updatedItems = latest.items.map { item ->
                        if (item.clientMsgId == clientMsgId && item.serverMessageId == null) {
                            item.copy(
                                outgoingStatus = ChatOutgoingStatus.FAILED,
                            )
                        } else {
                            item
                        }
                    }
                    mutableUiState.value = latest.copy(
                        items = updatedItems.toImmutableList(),
                        isSending = false,
                        actionFailure = result.failure,
                    )
                }
            }
        }
    }

    private fun loadThread(
        isRefresh: Boolean,
    ) {
        initialLoadJob?.cancel()
        initialLoadJob = viewModelScope.launch {
            val current = mutableUiState.value
            if (isRefresh && current is ChatThreadLoadedUiState) {
                mutableUiState.value = current.copy(
                    isRefreshing = true,
                    actionFailure = null,
                )
            } else if (!isRefresh) {
                mutableUiState.value = ChatThreadLoadingUiState
            }

            var resolvedConversationId = activeConversationId
            var resolvedCounterpart = initialCounterpartRaw
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let(::PrincipalId)
            var resolvedOrderNumber = initialOrderNumberRaw
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let(::OrderNumber)
            var resolvedOnline = initialCounterpartOnline

            if (resolvedConversationId == null) {
                val targetCounterpart = resolvedCounterpart
                if (targetCounterpart == null) {
                    mutableUiState.value = ChatThreadErrorUiState(
                        ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID),
                    )
                    return@launch
                }
                when (val opened = chatRepository.openConversation(
                    counterpart = targetCounterpart,
                    orderNumber = resolvedOrderNumber,
                )) {
                    is Ok -> {
                        val conv = opened.value
                        resolvedConversationId = conv.id
                        activeConversationId = conv.id
                        resolvedCounterpart = conv.counterpart
                        resolvedOrderNumber = conv.orderNumber ?: resolvedOrderNumber
                        resolvedOnline = conv.counterpartOnline
                    }
                    is Err -> {
                        mutableUiState.value = ChatThreadErrorUiState(opened.failure)
                        return@launch
                    }
                }
            } else if (isRefresh && resolvedCounterpart != null) {
                val refreshedConv = chatRepository.openConversation(
                    counterpart = resolvedCounterpart,
                    orderNumber = resolvedOrderNumber,
                )
                if (refreshedConv is Ok) {
                    resolvedOnline = refreshedConv.value.counterpartOnline
                }
            }

            val conversationId = resolvedConversationId
            val counterpart = resolvedCounterpart ?: PrincipalId("")
            when (val messagesResult = chatRepository.listMessages(conversationId = conversationId)) {
                is Ok -> {
                    val myPrincipal = currentPrincipalId()
                    val loadedServerItems = messagesResult.value.messages.map { msg ->
                        toTimelineItem(msg, myPrincipal)
                    }
                    val previousLoaded = mutableUiState.value as? ChatThreadLoadedUiState
                    val pendingLocalItems = previousLoaded?.items?.filter { item ->
                        item.serverMessageId == null &&
                            loadedServerItems.none { loaded ->
                                loaded.clientMsgId.isNotEmpty() && loaded.clientMsgId == item.clientMsgId
                            }
                    }.orEmpty()
                    val merged = applyCounterpartReadStatus(loadedServerItems + pendingLocalItems)
                    mutableUiState.value = ChatThreadLoadedUiState(
                        conversationId = conversationId,
                        counterpartPrincipalId = counterpart,
                        counterpartRole = resolvedRole,
                        orderNumber = resolvedOrderNumber,
                        counterpartOnline = resolvedOnline,
                        connectionStatus = chatRepository.connectionStatus.value.connectionStatus,
                        items = merged.toImmutableList(),
                        nextBefore = messagesResult.value.nextBefore,
                        isLoadingEarlier = false,
                        isRefreshing = false,
                        draftMessage = previousLoaded?.draftMessage.orEmpty(),
                        isSending = previousLoaded?.isSending == true,
                        validationFailure = previousLoaded?.validationFailure,
                        actionFailure = null,
                    )
                    markLatestIncomingRead(conversationId, merged)
                }
                is Err -> {
                    val latest = mutableUiState.value
                    if (latest is ChatThreadLoadedUiState) {
                        mutableUiState.value = latest.copy(
                            isRefreshing = false,
                            actionFailure = messagesResult.failure,
                        )
                    } else {
                        mutableUiState.value = ChatThreadErrorUiState(messagesResult.failure)
                    }
                }
            }
        }
    }

    private fun handleRealtimeEvent(
        event: ChatRealtimeEvent,
    ) {
        val current = mutableUiState.value as? ChatThreadLoadedUiState ?: return
        val myPrincipal = currentPrincipalId()
        when (event) {
            is ChatRealtimeMessageEvent -> {
                val msg = event.message
                if (msg.conversationId != current.conversationId) {
                    return
                }
                val reconciled = applyCounterpartReadStatus(
                    reconcileServerMessage(
                        existing = current.items,
                        incoming = msg,
                        myPrincipal = myPrincipal,
                    )
                )
                val fromOther = myPrincipal == null || msg.sender != myPrincipal
                mutableUiState.value = current.copy(
                    items = reconciled.toImmutableList(),
                    counterpartOnline = if (fromOther) true else current.counterpartOnline,
                )
                if (fromOther) {
                    markLatestIncomingRead(current.conversationId, reconciled)
                }
            }
            is ChatRealtimeReceiptEvent -> {
                val readState = event.receipt.readState
                if (readState.conversationId != current.conversationId) {
                    return
                }
                if (myPrincipal != null && readState.reader != myPrincipal) {
                    counterpartLastReadMessageId = readState.lastReadMessageId
                    val updated = applyCounterpartReadStatus(current.items)
                    mutableUiState.value = current.copy(
                        items = updated.toImmutableList(),
                        counterpartOnline = true,
                    )
                }
            }
            is ChatRealtimeSendReplyEvent -> {
                val reply = event.reply
                if (reply.status == ChatCommandStatus.REFUSED && reply.correlationId.isNotBlank()) {
                    val hasMatching = current.items.any { it.clientMsgId == reply.correlationId }
                    if (hasMatching) {
                        val mappedFailure = errorClassifier.classifyCommandError(reply.errorCode)
                        val machineCode = errorClassifier.mapCommandErrorMachineCode(reply.errorCode)
                        val updated = current.items.map { item ->
                            if (item.clientMsgId == reply.correlationId && item.serverMessageId == null) {
                                item.copy(
                                    outgoingStatus = ChatOutgoingStatus.FAILED,
                                    failureCode = machineCode,
                                )
                            } else {
                                item
                            }
                        }
                        mutableUiState.value = current.copy(
                            items = updated.toImmutableList(),
                            actionFailure = mappedFailure,
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    private fun markLatestIncomingRead(
        conversationId: ConversationId,
        items: List<ChatTimelineItem>,
    ) {
        val latestIncoming = items.lastOrNull { item ->
            !item.isFromCurrentUser && item.serverMessageId != null
        }?.serverMessageId ?: return
        if (latestIncoming == lastMarkedReadMessageId) {
            return
        }
        lastMarkedReadMessageId = latestIncoming
        viewModelScope.launch {
            chatRepository.markRead(
                conversationId = conversationId,
                lastReadMessageId = latestIncoming,
                clientReqId = requestIdGenerator.newRequestId(),
            )
        }
    }

    private fun reconcileServerMessage(
        existing: List<ChatTimelineItem>,
        incoming: ChatMessage,
        myPrincipal: PrincipalId?,
    ): List<ChatTimelineItem> {
        val mapped = toTimelineItem(incoming, myPrincipal)
        val indexByServerId = existing.indexOfFirst { it.serverMessageId == incoming.id }
        if (indexByServerId >= 0) {
            val copy = existing.toMutableList()
            val prev = copy[indexByServerId]
            copy[indexByServerId] = mapped.copy(
                outgoingStatus = if (prev.outgoingStatus == ChatOutgoingStatus.READ) {
                    ChatOutgoingStatus.READ
                } else {
                    mapped.outgoingStatus
                },
            )
            return copy
        }
        if (incoming.clientMsgId.isNotBlank()) {
            val indexByClientId = existing.indexOfFirst { item ->
                item.clientMsgId == incoming.clientMsgId
            }
            if (indexByClientId >= 0) {
                val copy = existing.toMutableList()
                val prev = copy[indexByClientId]
                copy[indexByClientId] = mapped.copy(
                    outgoingStatus = if (prev.outgoingStatus == ChatOutgoingStatus.READ) {
                        ChatOutgoingStatus.READ
                    } else {
                        mapped.outgoingStatus
                    },
                )
                return copy
            }
        }
        return existing + mapped
    }

    private fun applyCounterpartReadStatus(
        items: List<ChatTimelineItem>,
    ): List<ChatTimelineItem> {
        val watermark = counterpartLastReadMessageId ?: return items
        val watermarkIndex = items.indexOfLast { it.serverMessageId == watermark }
        if (watermarkIndex < 0) {
            return items
        }
        return items.mapIndexed { index, item ->
            if (index <= watermarkIndex &&
                item.isFromCurrentUser &&
                item.serverMessageId != null &&
                item.outgoingStatus != ChatOutgoingStatus.FAILED
            ) {
                item.copy(outgoingStatus = ChatOutgoingStatus.READ)
            } else {
                item
            }
        }
    }

    private fun toTimelineItem(
        message: ChatMessage,
        myPrincipal: PrincipalId?,
    ): ChatTimelineItem {
        val isMine = myPrincipal != null && message.sender == myPrincipal
        return ChatTimelineItem(
            localKey = message.id.value,
            serverMessageId = message.id,
            clientMsgId = message.clientMsgId,
            sender = message.sender,
            isFromCurrentUser = isMine,
            body = message.body,
            sentAtEpochMillis = message.sentAtEpochMillis,
            outgoingStatus = if (isMine) ChatOutgoingStatus.SENT else null,
        )
    }

    private fun currentPrincipalId(): PrincipalId? {
        return (sessionExecutionGateway.sessionState.value as? SessionSignedIn)?.session?.principalId
    }

    private fun parseRole(
        rawRole: String,
    ): ChatCounterpartRole {
        return when (rawRole.trim().uppercase()) {
            "SELLER" -> ChatCounterpartRole.SELLER
            "COURIER" -> ChatCounterpartRole.COURIER
            else -> ChatCounterpartRole.PARTICIPANT
        }
    }
}
