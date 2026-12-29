package com.kinetix.shop.services.chat

import com.kinetix.shop.core.concurrency.ApplicationScope
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.call.VoiceCallCommandReply
import com.kinetix.shop.models.call.VoiceCallRealtimeCallReplyEvent
import com.kinetix.shop.models.call.VoiceCallRealtimeSignalEvent
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatMarkReadReply
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatRealtimeMarkReadReplyEvent
import com.kinetix.shop.models.chat.ChatRealtimeMessageEvent
import com.kinetix.shop.models.chat.ChatRealtimeReceiptEvent
import com.kinetix.shop.models.chat.ChatRealtimeSendReplyEvent
import com.kinetix.shop.models.chat.ChatSendMessageReply
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.call.CommunicationCallProtoCodec
import com.kinetix.shop.services.realtime.JitterSource
import com.kinetix.shop.services.realtime.JwtExpiryExtractor
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.services.telemetry.CrashReporter
import java.net.URI
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class DefaultChatMqttClient @Inject constructor(
    private val configCheckResult: AppConfigCheckResult,
    private val transport: Mqtt5Transport,
    private val packetCodec: Mqtt5PacketCodec,
    private val protoCodec: CommunicationProtoCodec,
    private val callProtoCodec: CommunicationCallProtoCodec,
    private val inputValidator: ChatInputValidator,
    private val errorClassifier: CommunicationErrorClassifier,
    private val jwtExpiryExtractor: JwtExpiryExtractor,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val requestIdGenerator: RequestIdGenerator,
    private val jitterSource: JitterSource,
    private val clock: Clock,
    private val crashReporter: CrashReporter,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : ChatMqttClient {
    private val stateMutex = Mutex()
    private val statusFlow = MutableStateFlow(
        ChatStreamSnapshot(connectionStatus = ChatConnectionStatus.DISCONNECTED),
    )
    private val eventBus = MutableSharedFlow<ChatRealtimeEvent>(
        extraBufferCapacity = 128,
    )

    private val pendingSendCommands = linkedMapOf<String, CompletableDeferred<Result<ChatSendMessageReply>>>()
    private val pendingReadCommands = linkedMapOf<String, CompletableDeferred<Result<ChatMarkReadReply>>>()
    private val pendingCallCommands = linkedMapOf<String, CompletableDeferred<Result<VoiceCallCommandReply>>>()

    private var activeObserverCount: Int = 0
    private var connectionGeneration: Long = 0L
    private var nextPacketId: Int = 1
    private var activeHandle: Mqtt5ConnectionHandle? = null
    private var connectedPrincipalId: PrincipalId? = null
    private var connectedAccessToken: String? = null
    private var isSubscribed: Boolean = false
    private var isConnecting: Boolean = false
    private var pendingSubscribePacketId: Int? = null
    private var renewedForCurrentConnect: Boolean = false
    private var reconnectAttempt: Int = 0
    private var lastInboundEpochMillis: Long = 0L
    private var awaitingPingResp: Boolean = false
    private var pingSentAtEpochMillis: Long = 0L
    private var readyDeferred: CompletableDeferred<Result<Unit>>? = null
    private var keepAliveJob: Job? = null
    private var reconnectJob: Job? = null
    private var tokenExpiryJob: Job? = null
    private var connectJob: Job? = null

    override val connectionStatus: StateFlow<ChatStreamSnapshot> = statusFlow.asStateFlow()

    override val events: Flow<ChatRealtimeEvent> = eventBus.asSharedFlow()

    init {
        applicationScope.launch {
            sessionExecutionGateway.sessionState.collect { sessionState ->
                if (sessionState !is SessionSignedIn) {
                    stateMutex.withLock {
                        val failure = when (sessionState) {
                            is SessionSignedOut -> UnauthorizedFailure(code = "SESSION_ENDED")
                            is SessionUnreadable -> StorageFailure(
                                reason = StorageFailureReason.READ_FAILED,
                            )
                            else -> null
                        }
                        closeConnectionLocked(
                            sendDisconnect = true,
                            clearReconnect = true,
                        )
                        failAllPendingLocked(failure ?: UnauthorizedFailure(code = "SESSION_ENDED"))
                        statusFlow.value = ChatStreamSnapshot(
                            connectionStatus = ChatConnectionStatus.DISCONNECTED,
                            failure = failure,
                        )
                    }
                }
            }
        }
    }

    override fun acquireConnection(): Flow<ChatStreamSnapshot> = flow {
        stateMutex.withLock {
            activeObserverCount += 1
            if (activeObserverCount == 1) {
                ensureConnectedLocked(forceRenew = false)
            }
        }
        try {
            statusFlow.collect { snapshot ->
                emit(snapshot)
            }
        } finally {
            withContext(NonCancellable) {
                stateMutex.withLock {
                    activeObserverCount = (activeObserverCount - 1).coerceAtLeast(0)
                    if (activeObserverCount == 0 &&
                        pendingSendCommands.isEmpty() &&
                        pendingReadCommands.isEmpty() &&
                        pendingCallCommands.isEmpty()
                    ) {
                        closeConnectionLocked(
                            sendDisconnect = true,
                            clearReconnect = true,
                        )
                        statusFlow.value = ChatStreamSnapshot(
                            connectionStatus = ChatConnectionStatus.DISCONNECTED,
                            failure = null,
                        )
                    }
                }
            }
        }
    }

    override suspend fun sendMessage(
        conversationId: ConversationId,
        body: String,
        clientMsgId: String,
    ): Result<ChatSendMessageReply> {
        if (conversationId.value.isBlank()) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }
        val validatedBody = when (val checked = inputValidator.validateMessageBody(body)) {
            is Ok -> checked.value
            is Err -> return checked
        }
        if (!inputValidator.validateClientRequestId(clientMsgId)) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }

        val payload = protoCodec.encodeSendMessageCommand(
            clientMsgId = clientMsgId,
            conversationId = conversationId,
            body = validatedBody,
        )
        if (payload.size > NetworkPolicy.COMMUNICATION_MAX_OUTBOX_PAYLOAD_BYTES) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_TOO_LONG))
        }

        val readyResult = awaitConnectionReady()
        if (readyResult is Err) {
            return readyResult
        }

        val deferred = CompletableDeferred<Result<ChatSendMessageReply>>()
        val publishTarget = stateMutex.withLock {
            val handle = activeHandle
            val principal = connectedPrincipalId
            if (!isSubscribed || handle == null || principal == null) {
                return@withLock null
            }
            pendingSendCommands[clientMsgId] = deferred
            val packetId = allocatePacketIdLocked()
            val topic = ChatMqttTopics.outbox(principal)
            val bytes = packetCodec.encodePublish(
                topic = topic,
                payload = payload,
                packetId = packetId,
                qos = 1,
                correlationData = clientMsgId.toByteArray(StandardCharsets.UTF_8),
            )
            handle to bytes
        } ?: return Err(NetworkFailure())

        val sent = publishTarget.first.send(publishTarget.second)
        if (!sent) {
            stateMutex.withLock {
                pendingSendCommands.remove(clientMsgId)
            }
            return Err(NetworkFailure())
        }

        return try {
            val replyResult = withTimeoutOrNull(NetworkPolicy.COMMUNICATION_COMMAND_TIMEOUT_MILLIS.milliseconds) {
                deferred.await()
            }
            replyResult ?: Err(TimeoutFailure)
        } finally {
            withContext(NonCancellable) {
                stateMutex.withLock {
                    pendingSendCommands.remove(clientMsgId)
                    disconnectIfIdleLocked()
                }
            }
        }
    }

    override suspend fun markRead(
        conversationId: ConversationId,
        lastReadMessageId: MessageId,
        clientReqId: String,
    ): Result<ChatMarkReadReply> {
        if (conversationId.value.isBlank() ||
            lastReadMessageId.value.isBlank() ||
            !inputValidator.validateClientRequestId(clientReqId)
        ) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }

        val payload = protoCodec.encodeMarkReadCommand(
            clientReqId = clientReqId,
            conversationId = conversationId,
            lastReadMessageId = lastReadMessageId,
        )
        if (payload.size > NetworkPolicy.COMMUNICATION_MAX_READ_PAYLOAD_BYTES) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }

        val readyResult = awaitConnectionReady()
        if (readyResult is Err) {
            return readyResult
        }

        val deferred = CompletableDeferred<Result<ChatMarkReadReply>>()
        val publishTarget = stateMutex.withLock {
            val handle = activeHandle
            val principal = connectedPrincipalId
            if (!isSubscribed || handle == null || principal == null) {
                return@withLock null
            }
            pendingReadCommands[clientReqId] = deferred
            val packetId = allocatePacketIdLocked()
            val topic = ChatMqttTopics.read(principal)
            val bytes = packetCodec.encodePublish(
                topic = topic,
                payload = payload,
                packetId = packetId,
                qos = 1,
                correlationData = clientReqId.toByteArray(StandardCharsets.UTF_8),
            )
            handle to bytes
        } ?: return Err(NetworkFailure())

        val sent = publishTarget.first.send(publishTarget.second)
        if (!sent) {
            stateMutex.withLock {
                pendingReadCommands.remove(clientReqId)
            }
            return Err(NetworkFailure())
        }

        return try {
            val replyResult = withTimeoutOrNull(NetworkPolicy.COMMUNICATION_COMMAND_TIMEOUT_MILLIS.milliseconds) {
                deferred.await()
            }
            replyResult ?: Err(TimeoutFailure)
        } finally {
            withContext(NonCancellable) {
                stateMutex.withLock {
                    pendingReadCommands.remove(clientReqId)
                    disconnectIfIdleLocked()
                }
            }
        }
    }

    override suspend fun sendCallCommand(
        payload: ByteArray,
        clientReqId: String,
    ): Result<VoiceCallCommandReply> {
        if (payload.isEmpty() ||
            payload.size > NetworkPolicy.COMMUNICATION_MAX_CALL_PAYLOAD_BYTES ||
            !inputValidator.validateClientRequestId(clientReqId)
        ) {
            return Err(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID))
        }

        val readyResult = awaitConnectionReady()
        if (readyResult is Err) {
            return readyResult
        }

        val deferred = CompletableDeferred<Result<VoiceCallCommandReply>>()
        val publishTarget = stateMutex.withLock {
            val handle = activeHandle
            val principal = connectedPrincipalId
            if (!isSubscribed || handle == null || principal == null) {
                return@withLock null
            }
            pendingCallCommands[clientReqId] = deferred
            val packetId = allocatePacketIdLocked()
            val topic = ChatMqttTopics.call(principal)
            val bytes = packetCodec.encodePublish(
                topic = topic,
                payload = payload,
                packetId = packetId,
                qos = 1,
                correlationData = clientReqId.toByteArray(StandardCharsets.UTF_8),
            )
            handle to bytes
        } ?: return Err(NetworkFailure())

        val sent = publishTarget.first.send(publishTarget.second)
        if (!sent) {
            stateMutex.withLock {
                pendingCallCommands.remove(clientReqId)
            }
            return Err(NetworkFailure())
        }

        return try {
            val replyResult = withTimeoutOrNull(NetworkPolicy.COMMUNICATION_COMMAND_TIMEOUT_MILLIS.milliseconds) {
                deferred.await()
            }
            replyResult ?: Err(TimeoutFailure)
        } finally {
            withContext(NonCancellable) {
                stateMutex.withLock {
                    pendingCallCommands.remove(clientReqId)
                    disconnectIfIdleLocked()
                }
            }
        }
    }

    private suspend fun awaitConnectionReady(): Result<Unit> {
        val waiter = stateMutex.withLock {
            if (isSubscribed && activeHandle != null && connectedPrincipalId != null) {
                return Ok(Unit)
            }
            val currentReady = readyDeferred?.takeIf { !it.isCompleted }
                ?: CompletableDeferred<Result<Unit>>().also { readyDeferred = it }
            ensureConnectedLocked(forceRenew = false)
            currentReady
        }
        return withTimeoutOrNull(NetworkPolicy.COMMUNICATION_COMMAND_TIMEOUT_MILLIS.milliseconds) {
            waiter.await()
        } ?: Err(TimeoutFailure)
    }

    private fun ensureConnectedLocked(
        forceRenew: Boolean,
    ) {
        if (!forceRenew && (isSubscribed || isConnecting)) {
            return
        }
        val brokerHost = resolveBrokerHost()
        if (brokerHost == null) {
            val failure = UnavailableFailure(code = "CHAT_BROKER_UNCONFIGURED", retryAfterSeconds = null)
            completeReadyLocked(Err(failure))
            statusFlow.value = ChatStreamSnapshot(
                connectionStatus = ChatConnectionStatus.DISCONNECTED,
                failure = failure,
            )
            return
        }

        val sessionState = sessionExecutionGateway.sessionState.value
        val currentSession = (sessionState as? SessionSignedIn)?.session
        if (currentSession == null) {
            val failure = UnauthorizedFailure(code = "NOT_SIGNED_IN")
            completeReadyLocked(Err(failure))
            statusFlow.value = ChatStreamSnapshot(
                connectionStatus = ChatConnectionStatus.DISCONNECTED,
                failure = failure,
            )
            return
        }

        reconnectJob?.cancel()
        reconnectJob = null
        connectJob?.cancel()
        isConnecting = true
        statusFlow.value = ChatStreamSnapshot(
            connectionStatus = if (reconnectAttempt > 0) {
                ChatConnectionStatus.RECONNECTING
            } else {
                ChatConnectionStatus.CONNECTING
            },
            failure = null,
        )

        connectJob = applicationScope.launch {
            val resolvedSession = resolveFreshSession(
                currentSession = currentSession,
                forceRenew = forceRenew,
            )
            when (resolvedSession) {
                is Err -> {
                    stateMutex.withLock {
                        isConnecting = false
                        completeReadyLocked(resolvedSession)
                        if (resolvedSession.failure is UnauthorizedFailure) {
                            statusFlow.value = ChatStreamSnapshot(
                                connectionStatus = ChatConnectionStatus.DISCONNECTED,
                                failure = resolvedSession.failure,
                            )
                        } else {
                            scheduleReconnectLocked(resolvedSession.failure)
                        }
                    }
                }
                is Ok -> {
                    openTransportWithSession(
                        host = brokerHost,
                        session = resolvedSession.value,
                    )
                }
            }
        }
    }

    private suspend fun resolveFreshSession(
        currentSession: StoredSession,
        forceRenew: Boolean,
    ): Result<StoredSession> {
        val nowSeconds = clock.nowEpochSeconds()
        val jwtExp = jwtExpiryExtractor.extractExpiryEpochSeconds(currentSession.accessToken)
        val effectiveExp = if (jwtExp != null && jwtExp < currentSession.expiresAtEpochSeconds) {
            jwtExp
        } else {
            currentSession.expiresAtEpochSeconds
        }
        val needsRenewal = forceRenew ||
            effectiveExp <= nowSeconds + NetworkPolicy.PROACTIVE_REFRESH_MARGIN_SECONDS
        if (!needsRenewal) {
            return Ok(currentSession)
        }
        return sessionExecutionGateway.renewSession(
            failedAccessToken = currentSession.accessToken,
        )
    }

    private suspend fun openTransportWithSession(
        host: String,
        session: StoredSession,
    ) {
        stateMutex.withLock {
            if (activeObserverCount == 0 && readyDeferred == null) {
                isConnecting = false
                return
            }
            closeConnectionLocked(
                sendDisconnect = false,
                clearReconnect = false,
            )
            val generation = ++connectionGeneration
            connectedPrincipalId = session.principalId
            connectedAccessToken = session.accessToken
            isConnecting = true
            isSubscribed = false
            pendingSubscribePacketId = null
            lastInboundEpochMillis = clock.nowEpochMillis()
            awaitingPingResp = false

            val rawClientSuffix = requestIdGenerator.newRequestId().replace("-", "").take(16)
            val safeSuffix = inputValidator.sanitizeClientIdSegment(rawClientSuffix).ifEmpty { "device" }
            val clientId = "kinetix-android-$safeSuffix"

            val config = Mqtt5ConnectionConfig(
                host = host,
                port = NetworkPolicy.COMMUNICATION_MQTT_PORT,
                clientId = clientId,
                username = session.principalId.value,
                password = session.accessToken.toByteArray(StandardCharsets.UTF_8),
                keepAliveSeconds = NetworkPolicy.COMMUNICATION_MQTT_KEEP_ALIVE_SECONDS,
            )

            val listener = object : Mqtt5TransportListener {
                override fun onPacketReceived(
                    packet: Mqtt5Packet,
                ) {
                    applicationScope.launch {
                        handlePacket(generation, packet)
                    }
                }

                override fun onClosed(
                    isTimeout: Boolean,
                    isError: Boolean,
                ) {
                    applicationScope.launch {
                        handleTransportClosed(
                            generation = generation,
                            isTimeout = isTimeout,
                            isError = isError,
                        )
                    }
                }
            }

            activeHandle = transport.connect(
                config = config,
                listener = listener,
            )
        }
    }

    private suspend fun handlePacket(
        generation: Long,
        packet: Mqtt5Packet,
    ) {
        when (packet) {
            is Mqtt5ConnAckPacket -> handleConnAck(generation, packet)
            is Mqtt5SubAckPacket -> handleSubAck(generation, packet)
            is Mqtt5PublishPacket -> handlePublish(generation, packet)
            is Mqtt5PubAckPacket -> handlePubAck(generation)
            is Mqtt5PingRespPacket -> handlePingResp(generation)
            is Mqtt5DisconnectPacket -> handleDisconnect(generation, packet)
        }
    }

    private suspend fun handleConnAck(
        generation: Long,
        packet: Mqtt5ConnAckPacket,
    ) {
        val subscribeRequest = stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            lastInboundEpochMillis = clock.nowEpochMillis()
            if (packet.reasonCode == Mqtt5PacketCodec.REASON_SUCCESS) {
                val principal = connectedPrincipalId ?: return
                val handle = activeHandle ?: return
                val packetId = allocatePacketIdLocked()
                pendingSubscribePacketId = packetId
                val filters = listOf(
                    ChatMqttTopics.messages(principal),
                    ChatMqttTopics.receipts(principal),
                    ChatMqttTopics.replies(principal),
                    ChatMqttTopics.calls(principal),
                )
                val subscribeBytes = packetCodec.encodeSubscribe(
                    packetId = packetId,
                    topicFilters = filters,
                    qos = 1,
                )
                handle to subscribeBytes
            } else {
                val isAuthRefused = packet.reasonCode == Mqtt5PacketCodec.REASON_BAD_USERNAME_OR_PASSWORD ||
                    packet.reasonCode == Mqtt5PacketCodec.REASON_NOT_AUTHORIZED
                closeConnectionLocked(
                    sendDisconnect = false,
                    clearReconnect = false,
                )
                if (isAuthRefused && !renewedForCurrentConnect) {
                    renewedForCurrentConnect = true
                    ensureConnectedLocked(forceRenew = true)
                } else if (isAuthRefused) {
                    val failure = UnauthorizedFailure(code = "SESSION_EXPIRED")
                    completeReadyLocked(Err(failure))
                    failAllPendingLocked(failure)
                    statusFlow.value = ChatStreamSnapshot(
                        connectionStatus = ChatConnectionStatus.DISCONNECTED,
                        failure = failure,
                    )
                } else {
                    val failure = UnavailableFailure(code = "CHAT_DEPENDENCY_UNAVAILABLE", retryAfterSeconds = null)
                    completeReadyLocked(Err(failure))
                    scheduleReconnectLocked(failure)
                }
                null
            }
        } ?: return

        val sent = subscribeRequest.first.send(subscribeRequest.second)
        if (!sent) {
            handleTransportClosed(
                generation = generation,
                isTimeout = false,
                isError = true,
            )
        }
    }

    private suspend fun handleSubAck(
        generation: Long,
        packet: Mqtt5SubAckPacket,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            lastInboundEpochMillis = clock.nowEpochMillis()
            if (pendingSubscribePacketId != packet.packetId) {
                return
            }
            pendingSubscribePacketId = null
            val allGranted = packet.reasonCodes.size == 4 && packet.reasonCodes.all { code ->
                code in 0..2
            }
            if (!allGranted) {
                crashReporter.recordNonFatal(
                    throwable = IllegalStateException("CHAT_SUBACK_REFUSED"),
                    contextMap = mapOf("event" to "CHAT_SUBACK_REFUSED"),
                )
                closeConnectionLocked(
                    sendDisconnect = true,
                    clearReconnect = false,
                )
                val failure = UnavailableFailure(code = "CHAT_DEPENDENCY_UNAVAILABLE", retryAfterSeconds = null)
                completeReadyLocked(Err(failure))
                scheduleReconnectLocked(failure)
                return
            }

            isConnecting = false
            isSubscribed = true
            renewedForCurrentConnect = false
            reconnectAttempt = 0
            statusFlow.value = ChatStreamSnapshot(
                connectionStatus = ChatConnectionStatus.LIVE,
                failure = null,
            )
            completeReadyLocked(Ok(Unit))
            startKeepAliveLocked(generation)
            scheduleTokenExpiryRefreshLocked(generation)
        }
    }

    private suspend fun handlePublish(
        generation: Long,
        packet: Mqtt5PublishPacket,
    ) {
        val ackTarget = stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            lastInboundEpochMillis = clock.nowEpochMillis()
            awaitingPingResp = false
            val principal = connectedPrincipalId ?: return
            val handle = activeHandle
            val ackBytes = if (packet.qos == 1 && packet.packetId != null && handle != null) {
                handle to packetCodec.encodePubAck(packet.packetId)
            } else {
                null
            }
            principal to ackBytes
        }

        ackTarget.second?.let { (handle, bytes) ->
            handle.send(bytes)
        }

        val principal = ackTarget.first
        when (packet.topic) {
            ChatMqttTopics.messages(principal) -> {
                val decoded = protoCodec.decodeChatMessage(packet.payload) ?: return
                eventBus.tryEmit(ChatRealtimeMessageEvent(decoded))
            }
            ChatMqttTopics.receipts(principal) -> {
                val decoded = protoCodec.decodeReadReceiptEvent(packet.payload) ?: return
                eventBus.tryEmit(ChatRealtimeReceiptEvent(decoded))
            }
            ChatMqttTopics.calls(principal) -> {
                val decoded = callProtoCodec.decodeCallEvent(packet.payload) ?: return
                eventBus.tryEmit(VoiceCallRealtimeSignalEvent(decoded))
            }
            ChatMqttTopics.replies(principal) -> {
                val decoded = protoCodec.decodeCommandReply(packet.payload) ?: return
                val fallbackCorrelation = packet.correlationData?.let { raw ->
                    String(raw, StandardCharsets.UTF_8)
                }.orEmpty()
                when (decoded) {
                    is ChatRealtimeSendReplyEvent -> {
                        val resolvedCorrelation = decoded.reply.correlationId.ifBlank { fallbackCorrelation }
                        val normalizedReply = decoded.reply.copy(correlationId = resolvedCorrelation)
                        val result = if (normalizedReply.status == ChatCommandStatus.ACCEPTED) {
                            Ok(normalizedReply)
                        } else {
                            Err(errorClassifier.classifyCommandError(normalizedReply.errorCode))
                        }
                        val deferred = stateMutex.withLock {
                            pendingSendCommands.remove(resolvedCorrelation)
                        }
                        deferred?.complete(result)
                        eventBus.tryEmit(ChatRealtimeSendReplyEvent(normalizedReply))
                    }
                    is ChatRealtimeMarkReadReplyEvent -> {
                        val resolvedCorrelation = decoded.reply.correlationId.ifBlank { fallbackCorrelation }
                        val normalizedReply = decoded.reply.copy(correlationId = resolvedCorrelation)
                        val result = if (normalizedReply.status == ChatCommandStatus.ACCEPTED) {
                            Ok(normalizedReply)
                        } else {
                            Err(errorClassifier.classifyCommandError(normalizedReply.errorCode))
                        }
                        val deferred = stateMutex.withLock {
                            pendingReadCommands.remove(resolvedCorrelation)
                        }
                        deferred?.complete(result)
                        eventBus.tryEmit(ChatRealtimeMarkReadReplyEvent(normalizedReply))
                    }
                    is VoiceCallRealtimeCallReplyEvent -> {
                        val resolvedCorrelation = decoded.reply.correlationId.ifBlank { fallbackCorrelation }
                        val normalizedReply = decoded.reply.copy(correlationId = resolvedCorrelation)
                        val result = if (normalizedReply.status == ChatCommandStatus.ACCEPTED) {
                            Ok(normalizedReply)
                        } else {
                            Err(errorClassifier.classifyCommandError(normalizedReply.errorCode))
                        }
                        val deferred = stateMutex.withLock {
                            pendingCallCommands.remove(resolvedCorrelation)
                        }
                        deferred?.complete(result)
                        eventBus.tryEmit(VoiceCallRealtimeCallReplyEvent(normalizedReply))
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun handlePubAck(
        generation: Long,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            lastInboundEpochMillis = clock.nowEpochMillis()
            awaitingPingResp = false
        }
    }

    private suspend fun handlePingResp(
        generation: Long,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            lastInboundEpochMillis = clock.nowEpochMillis()
            awaitingPingResp = false
        }
    }

    private suspend fun handleDisconnect(
        generation: Long,
        packet: Mqtt5DisconnectPacket,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            val requiresTokenRenew = packet.reasonCode == Mqtt5PacketCodec.REASON_NOT_AUTHORIZED ||
                packet.reasonCode == Mqtt5PacketCodec.REASON_ADMINISTRATIVE_ACTION
            closeConnectionLocked(
                sendDisconnect = false,
                clearReconnect = false,
            )
            failAllPendingLocked(NetworkFailure())
            if (activeObserverCount == 0) {
                statusFlow.value = ChatStreamSnapshot(
                    connectionStatus = ChatConnectionStatus.DISCONNECTED,
                    failure = null,
                )
                return
            }
            if (requiresTokenRenew && !renewedForCurrentConnect) {
                renewedForCurrentConnect = true
                ensureConnectedLocked(forceRenew = true)
            } else {
                scheduleReconnectLocked(NetworkFailure())
            }
        }
    }

    private suspend fun handleTransportClosed(
        generation: Long,
        isTimeout: Boolean,
        isError: Boolean,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }
            closeConnectionLocked(
                sendDisconnect = false,
                clearReconnect = false,
            )
            val failure: Failure = if (isTimeout) TimeoutFailure else NetworkFailure()
            completeReadyLocked(Err(failure))
            failAllPendingLocked(failure)
            if (activeObserverCount == 0) {
                statusFlow.value = ChatStreamSnapshot(
                    connectionStatus = ChatConnectionStatus.DISCONNECTED,
                    failure = null,
                )
                return
            }
            scheduleReconnectLocked(if (isError || isTimeout) failure else NetworkFailure())
        }
    }

    private fun startKeepAliveLocked(
        generation: Long,
    ) {
        keepAliveJob?.cancel()
        keepAliveJob = applicationScope.launch {
            while (true) {
                delay(NetworkPolicy.COMMUNICATION_MQTT_PING_INTERVAL_MILLIS.milliseconds)
                val pingTarget = stateMutex.withLock {
                    if (generation != connectionGeneration || !isSubscribed) {
                        return@launch
                    }
                    val now = clock.nowEpochMillis()
                    if (awaitingPingResp &&
                        now - pingSentAtEpochMillis >= NetworkPolicy.COMMUNICATION_MQTT_PONG_TIMEOUT_MILLIS
                    ) {
                        closeConnectionLocked(
                            sendDisconnect = false,
                            clearReconnect = false,
                        )
                        failAllPendingLocked(TimeoutFailure)
                        scheduleReconnectLocked(TimeoutFailure)
                        return@launch
                    }
                    val handle = activeHandle ?: return@launch
                    awaitingPingResp = true
                    pingSentAtEpochMillis = now
                    handle
                }
                val sent = pingTarget.send(packetCodec.encodePingReq())
                if (!sent) {
                    handleTransportClosed(
                        generation = generation,
                        isTimeout = false,
                        isError = true,
                    )
                    return@launch
                }
            }
        }
    }

    private fun scheduleTokenExpiryRefreshLocked(
        generation: Long,
    ) {
        tokenExpiryJob?.cancel()
        val token = connectedAccessToken ?: return
        val exp = jwtExpiryExtractor.extractExpiryEpochSeconds(token) ?: return
        val nowSeconds = clock.nowEpochSeconds()
        val delaySeconds = (exp - NetworkPolicy.PROACTIVE_REFRESH_MARGIN_SECONDS - nowSeconds)
            .coerceAtLeast(1L)
        tokenExpiryJob = applicationScope.launch {
            delay((delaySeconds * NetworkPolicy.ONE_SECOND_MILLIS).milliseconds)
            stateMutex.withLock {
                if (generation != connectionGeneration || activeObserverCount == 0) {
                    return@withLock
                }
                closeConnectionLocked(
                    sendDisconnect = true,
                    clearReconnect = false,
                )
                ensureConnectedLocked(forceRenew = true)
            }
        }
    }

    private fun scheduleReconnectLocked(
        failure: Failure,
    ) {
        if (activeObserverCount == 0) {
            statusFlow.value = ChatStreamSnapshot(
                connectionStatus = ChatConnectionStatus.DISCONNECTED,
                failure = null,
            )
            return
        }
        val shift = reconnectAttempt.coerceAtMost(4)
        reconnectAttempt += 1
        val baseDelay = (NetworkPolicy.COMMUNICATION_MQTT_RECONNECT_INITIAL_DELAY_MILLIS shl shift)
            .coerceAtMost(NetworkPolicy.COMMUNICATION_MQTT_RECONNECT_MAX_DELAY_MILLIS)
        val jitteredDelay = (baseDelay * (0.8 + jitterSource.nextFraction() * 0.4)).toLong()
            .coerceAtLeast(NetworkPolicy.COMMUNICATION_MQTT_RECONNECT_INITIAL_DELAY_MILLIS)

        statusFlow.value = ChatStreamSnapshot(
            connectionStatus = ChatConnectionStatus.RECONNECTING,
            failure = failure,
        )
        reconnectJob?.cancel()
        reconnectJob = applicationScope.launch {
            delay(jitteredDelay.milliseconds)
            stateMutex.withLock {
                if (activeObserverCount > 0 && !isSubscribed && !isConnecting) {
                    ensureConnectedLocked(forceRenew = false)
                }
            }
        }
    }

    private fun disconnectIfIdleLocked() {
        if (activeObserverCount == 0 &&
            pendingSendCommands.isEmpty() &&
            pendingReadCommands.isEmpty() &&
            pendingCallCommands.isEmpty()
        ) {
            closeConnectionLocked(
                sendDisconnect = true,
                clearReconnect = true,
            )
            statusFlow.value = ChatStreamSnapshot(
                connectionStatus = ChatConnectionStatus.DISCONNECTED,
                failure = null,
            )
        }
    }

    private fun closeConnectionLocked(
        sendDisconnect: Boolean,
        clearReconnect: Boolean,
    ) {
        connectionGeneration += 1
        keepAliveJob?.cancel()
        keepAliveJob = null
        tokenExpiryJob?.cancel()
        tokenExpiryJob = null
        connectJob?.cancel()
        connectJob = null
        if (clearReconnect) {
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectAttempt = 0
            renewedForCurrentConnect = false
        }
        isConnecting = false
        isSubscribed = false
        pendingSubscribePacketId = null
        awaitingPingResp = false
        connectedPrincipalId = null
        connectedAccessToken = null
        activeHandle?.close(sendDisconnect = sendDisconnect)
        activeHandle = null
    }

    private fun completeReadyLocked(
        result: Result<Unit>,
    ) {
        val current = readyDeferred
        if (current != null && !current.isCompleted) {
            current.complete(result)
        }
        readyDeferred = null
    }

    private fun failAllPendingLocked(
        failure: Failure,
    ) {
        val sendCopy = pendingSendCommands.values.toList()
        pendingSendCommands.clear()
        sendCopy.forEach { deferred ->
            if (!deferred.isCompleted) {
                deferred.complete(Err(failure))
            }
        }
        val readCopy = pendingReadCommands.values.toList()
        pendingReadCommands.clear()
        readCopy.forEach { deferred ->
            if (!deferred.isCompleted) {
                deferred.complete(Err(failure))
            }
        }
        val callCopy = pendingCallCommands.values.toList()
        pendingCallCommands.clear()
        callCopy.forEach { deferred ->
            if (!deferred.isCompleted) {
                deferred.complete(Err(failure))
            }
        }
    }

    private fun allocatePacketIdLocked(): Int {
        val current = nextPacketId
        nextPacketId = if (current >= 65535) 1 else current + 1
        return current
    }

    private fun resolveBrokerHost(): String? {
        val valid = configCheckResult as? AppConfigValid ?: return null
        return try {
            URI(valid.config.httpBase).host?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
