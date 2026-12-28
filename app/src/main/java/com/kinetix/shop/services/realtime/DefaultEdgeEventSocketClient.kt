package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.concurrency.ApplicationScope
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.RequestIdGenerator
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.services.telemetry.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class DefaultEdgeEventSocketClient @Inject constructor(
    private val configCheckResult: AppConfigCheckResult,
    private val transport: WebSocketTransport,
    private val frameParser: EventSocketFrameParser,
    private val jwtExpiryExtractor: JwtExpiryExtractor,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val requestIdGenerator: RequestIdGenerator,
    private val jitterSource: JitterSource,
    private val clock: Clock,
    private val crashReporter: CrashReporter,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : EdgeEventSocketClient {
    private val stateMutex = Mutex()
    private val budgetTracker = ReconnectBudgetTracker()
    private val subscriptions = linkedMapOf<OrderId, TrackedOrderSubscription>()
    private val pendingCommandRequestIds = mutableSetOf<String>()

    private var nextSubscriberId: Long = 0L
    private var connectionGeneration: Long = 0L
    private var activeHandle: WebSocketConnectionHandle? = null
    private var isSocketOpen: Boolean = false
    private var isConnecting: Boolean = false
    private var connectedAccessToken: String? = null
    private var connectedTokenExpiresAtEpochSeconds: Long = 0L
    private var renewedForCurrentConnect: Boolean = false
    private var lastInboundFrameEpochMillis: Long = 0L
    private var awaitingPongRequestId: String? = null
    private var pingSentAtEpochMillis: Long = 0L
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var renewAndConnectJob: Job? = null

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
                            closeCode = CLOSE_NORMAL,
                            closeReason = "SIGNED_OUT",
                            clearReconnect = true,
                        )
                        subscriptions.values.forEach { sub ->
                            sub.acknowledged = false
                            sub.pendingSubscribeRequestId = null
                            sub.emitSnapshot(
                                status = TrackingConnectionStatus.DISCONNECTED,
                                failure = failure,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun observeOrder(
        orderId: OrderId,
        orderNumber: OrderNumber,
    ): Flow<TrackingStreamState> = flow {
        val registration = stateMutex.withLock {
            val subscriberId = ++nextSubscriberId
            val existing = subscriptions[orderId]
            val sub = if (existing != null) {
                existing.orderNumber = orderNumber
                existing.subscriberIds.add(subscriberId)
                existing
            } else {
                val created = TrackedOrderSubscription(
                    orderId = orderId,
                    orderNumber = orderNumber,
                    stateFlow = MutableStateFlow(
                        TrackingStreamState(
                            connectionStatus = TrackingConnectionStatus.CONNECTING,
                            orderNumber = orderNumber,
                            latestLocation = null,
                            trailPoints = emptyList(),
                            lastPositionReceivedEpochMillis = null,
                            lastFrameReceivedEpochMillis = null,
                            failure = null,
                        )
                    ),
                )
                created.subscriberIds.add(subscriberId)
                subscriptions[orderId] = created
                created
            }

            sub.terminalFailed = false
            sub.upstreamRetryCount = 0
            ensureConnectedAndSubscribedLocked(sub)
            subscriberId to sub.stateFlow
        }

        val subscriberId = registration.first
        val stateFlow = registration.second
        try {
            stateFlow.collect { snapshot ->
                emit(snapshot)
            }
        } finally {
            withContext(NonCancellable) {
                unregisterSubscriber(
                    orderId = orderId,
                    subscriberId = subscriberId,
                )
            }
        }
    }

    override fun disconnectAll() {
        applicationScope.launch {
            stateMutex.withLock {
                closeConnectionLocked(
                    closeCode = CLOSE_NORMAL,
                    closeReason = "DISCONNECT_ALL",
                    clearReconnect = true,
                )
                subscriptions.values.forEach { sub ->
                    sub.acknowledged = false
                    sub.pendingSubscribeRequestId = null
                    sub.emitSnapshot(
                        status = TrackingConnectionStatus.DISCONNECTED,
                    )
                }
            }
        }
    }

    private suspend fun unregisterSubscriber(
        orderId: OrderId,
        subscriberId: Long,
    ) {
        stateMutex.withLock {
            val sub = subscriptions[orderId] ?: return
            sub.subscriberIds.remove(subscriberId)
            if (sub.hasSubscribers()) {
                return
            }

            subscriptions.remove(orderId)
            val handle = activeHandle
            if (isSocketOpen && handle != null && subscriptions.isNotEmpty()) {
                val requestId = requestIdGenerator.newRequestId()
                pendingCommandRequestIds.add(requestId)
                handle.sendText(
                    frameParser.encodeUnsubscribe(
                        requestId = requestId,
                        orderId = orderId,
                    )
                )
            }

            if (subscriptions.isEmpty()) {
                closeConnectionLocked(
                    closeCode = CLOSE_NORMAL,
                    closeReason = "NO_SUBSCRIBERS",
                    clearReconnect = true,
                )
            }
        }
    }

    private fun ensureConnectedAndSubscribedLocked(
        sub: TrackedOrderSubscription,
    ) {
        val currentState = sessionExecutionGateway.sessionState.value
        if (currentState !is SessionSignedIn) {
            sub.emitSnapshot(
                status = TrackingConnectionStatus.FAILED,
                failure = UnauthorizedFailure(code = "NOT_SIGNED_IN"),
            )
            return
        }

        if (isSocketOpen && activeHandle != null) {
            if (isConnectedTokenExpired()) {
                val staleToken = connectedAccessToken
                closeConnectionLocked(
                    closeCode = CLOSE_NORMAL,
                    closeReason = "TOKEN_EXPIRED",
                    clearReconnect = true,
                )
                sub.emitSnapshot(
                    status = TrackingConnectionStatus.RECONNECTING,
                )
                launchRenewAndReconnectLocked(
                    failedAccessToken = staleToken,
                    markRenewedForNextConnect = true,
                )
            } else if (!sub.acknowledged && sub.pendingSubscribeRequestId == null) {
                sendSubscribeLocked(sub)
            }
            return
        }

        if (!isConnecting && reconnectJob == null && renewAndConnectJob == null) {
            startConnectAttemptLocked(
                session = currentState.session,
                resetRenewGuard = true,
            )
        }
    }

    private fun startConnectAttemptLocked(
        session: StoredSession,
        resetRenewGuard: Boolean,
    ) {
        val validConfig = configCheckResult as? AppConfigValid
        if (validConfig == null) {
            markAllActiveFailedLocked(
                status = TrackingConnectionStatus.FAILED,
                failure = UnavailableFailure(
                    code = "CONFIG_INVALID",
                    retryAfterSeconds = null,
                ),
            )
            return
        }

        if (subscriptions.isEmpty()) {
            return
        }

        val effectiveExpiry = resolveEffectiveExpirySeconds(session)
        if (clock.nowEpochSeconds() >= effectiveExpiry && (!renewedForCurrentConnect || resetRenewGuard)) {
            if (resetRenewGuard) {
                renewedForCurrentConnect = false
            }
            launchRenewAndReconnectLocked(
                failedAccessToken = session.accessToken,
                markRenewedForNextConnect = true,
            )
            return
        }

        if (resetRenewGuard) {
            renewedForCurrentConnect = false
        }

        val nowMillis = clock.nowEpochMillis()
        val windowWait = computeHandshakeWindowWaitLocked(nowMillis)
        if (windowWait > 0L) {
            scheduleReconnectAfterDelayLocked(
                delayMillis = windowWait,
                failure = RateLimitedFailure(
                    retryAfterSeconds = ((windowWait + 999L) / 1000L).toInt().coerceAtLeast(1),
                ),
            )
            return
        }

        isConnecting = true
        isSocketOpen = false
        connectedAccessToken = session.accessToken
        connectedTokenExpiresAtEpochSeconds = effectiveExpiry
        val generation = ++connectionGeneration
        val requestId = requestIdGenerator.newRequestId()
        val url = "${validConfig.config.wsBase}$EVENTS_WS_PATH"
        budgetTracker.recordHandshakeAttempt(nowMillis)

        subscriptions.values.filter { !it.terminalFailed }.forEach { sub ->
            sub.acknowledged = false
            sub.pendingSubscribeRequestId = null
            sub.emitSnapshot(
                status = TrackingConnectionStatus.CONNECTING,
            )
        }

        val listener = object : WebSocketTransportListener {
            override fun onOpen(
                handle: WebSocketConnectionHandle,
            ) {
                applicationScope.launch {
                    handleOpen(
                        generation = generation,
                        handle = handle,
                    )
                }
            }

            override fun onMessage(
                text: String,
            ) {
                applicationScope.launch {
                    handleMessage(
                        generation = generation,
                        rawText = text,
                    )
                }
            }

            override fun onClosing(
                code: Int,
                reason: String,
            ) {
                applicationScope.launch {
                    handleClosed(
                        generation = generation,
                    )
                }
            }

            override fun onClosed(
                code: Int,
                reason: String,
            ) {
                applicationScope.launch {
                    handleClosed(
                        generation = generation,
                    )
                }
            }

            override fun onFailure(
                failure: WebSocketHandshakeFailure,
            ) {
                applicationScope.launch {
                    handleFailure(
                        generation = generation,
                        failure = failure,
                    )
                }
            }
        }

        activeHandle = transport.connect(
            url = url,
            accessToken = session.accessToken,
            requestId = requestId,
            listener = listener,
        )
    }

    private suspend fun handleOpen(
        generation: Long,
        handle: WebSocketConnectionHandle,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                handle.close(CLOSE_NORMAL, "STALE_GENERATION")
                return
            }

            if (subscriptions.isEmpty()) {
                closeConnectionLocked(
                    closeCode = CLOSE_NORMAL,
                    closeReason = "NO_SUBSCRIBERS",
                    clearReconnect = true,
                )
                return
            }

            activeHandle = handle
            isConnecting = false
            isSocketOpen = true
            renewedForCurrentConnect = false
            budgetTracker.recordConnected()
            pendingCommandRequestIds.clear()
            awaitingPongRequestId = null
            lastInboundFrameEpochMillis = clock.nowEpochMillis()
            startHeartbeatLocked(generation)

            subscriptions.values.filter { !it.terminalFailed }.forEach { sub ->
                sendSubscribeLocked(sub)
            }
        }
    }

    private suspend fun handleMessage(
        generation: Long,
        rawText: String,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration || !isSocketOpen) {
                return
            }

            val nowMillis = clock.nowEpochMillis()
            lastInboundFrameEpochMillis = nowMillis

            val frame = frameParser.parseInbound(rawText) ?: return
            when (frame) {
                is EventSocketPongFrame -> {
                    if (awaitingPongRequestId == null || frame.requestId == null || awaitingPongRequestId == frame.requestId) {
                        awaitingPongRequestId = null
                    }
                }

                is EventSocketAckFrame -> {
                    handleAckFrameLocked(
                        frame = frame,
                        nowMillis = nowMillis,
                    )
                }

                is EventSocketErrorFrame -> {
                    handleErrorFrameLocked(
                        frame = frame,
                    )
                }

                is EventSocketLocationFrame -> {
                    handleLocationFrameLocked(
                        location = frame.location,
                        nowMillis = nowMillis,
                    )
                }

                is EventSocketOrderStatusFrame -> {
                    handleOrderStatusFrameLocked(
                        statusUpdate = frame.statusUpdate,
                        nowMillis = nowMillis,
                    )
                }

                is EventSocketUnknownFrame -> Unit
            }
        }
    }

    private fun handleAckFrameLocked(
        frame: EventSocketAckFrame,
        nowMillis: Long,
    ) {
        if (frame.requestId != null) {
            pendingCommandRequestIds.remove(frame.requestId)
        }

        if (!frame.subscribed) {
            return
        }

        val target = findSubscriptionForAckLocked(frame) ?: return
        if (frame.orderNumber != null) {
            target.orderNumber = frame.orderNumber
        }
        target.pendingSubscribeRequestId = null
        target.acknowledged = true
        target.upstreamRetryCount = 0
        target.lastFrameReceivedEpochMillis = nowMillis
        val status = if (target.latestLocation != null) {
            TrackingConnectionStatus.TRACKING_LIVE
        } else {
            TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION
        }
        target.emitSnapshot(status = status)
    }

    private fun handleErrorFrameLocked(
        frame: EventSocketErrorFrame,
    ) {
        if (frame.requestId != null) {
            pendingCommandRequestIds.remove(frame.requestId)
        }

        val target = if (frame.requestId != null) {
            subscriptions.values.firstOrNull { it.pendingSubscribeRequestId == frame.requestId }
        } else {
            null
        }
        if (target != null) {
            target.pendingSubscribeRequestId = null
        }

        when (frame.code) {
            "UPSTREAM_UNAVAILABLE" -> {
                if (isConnectedTokenExpired()) {
                    val staleToken = connectedAccessToken
                    closeConnectionLocked(
                        closeCode = CLOSE_NORMAL,
                        closeReason = "TOKEN_EXPIRED",
                        clearReconnect = true,
                    )
                    markAllActiveReconnectingLocked(failure = null)
                    launchRenewAndReconnectLocked(
                        failedAccessToken = staleToken,
                        markRenewedForNextConnect = true,
                    )
                } else if (target != null) {
                    if (target.upstreamRetryCount < MAX_UPSTREAM_SUBSCRIBE_RETRIES) {
                        target.upstreamRetryCount += 1
                        target.emitSnapshot(
                            status = TrackingConnectionStatus.RECONNECTING,
                            failure = UnavailableFailure(
                                code = "UPSTREAM_UNAVAILABLE",
                                retryAfterSeconds = null,
                            ),
                        )
                        scheduleResubscribeForOrderLocked(
                            orderId = target.orderId,
                            generation = connectionGeneration,
                            delayMillis = NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS,
                        )
                    } else {
                        target.terminalFailed = true
                        target.emitSnapshot(
                            status = TrackingConnectionStatus.FAILED,
                            failure = UnavailableFailure(
                                code = "UPSTREAM_UNAVAILABLE",
                                retryAfterSeconds = null,
                            ),
                        )
                    }
                }
            }

            "TOO_MANY_REQUESTS" -> {
                if (target != null) {
                    val delayMillis = budgetTracker.nextDelayForFailure(
                        nowMillis = clock.nowEpochMillis(),
                        jitterFraction = jitterSource.nextFraction(),
                    )
                    target.emitSnapshot(
                        status = TrackingConnectionStatus.RECONNECTING,
                        failure = RateLimitedFailure(
                            retryAfterSeconds = ((delayMillis + 999L) / 1000L).toInt().coerceAtLeast(1),
                        ),
                    )
                    scheduleResubscribeForOrderLocked(
                        orderId = target.orderId,
                        generation = connectionGeneration,
                        delayMillis = delayMillis,
                    )
                }
            }

            "ORDER_NOT_FOUND" -> {
                if (target != null) {
                    target.terminalFailed = true
                    target.emitSnapshot(
                        status = TrackingConnectionStatus.FAILED,
                        failure = NotFoundFailure(code = "ORDER_NOT_FOUND"),
                    )
                }
            }

            "FORBIDDEN" -> {
                if (target != null) {
                    target.terminalFailed = true
                    target.emitSnapshot(
                        status = TrackingConnectionStatus.FAILED,
                        failure = ForbiddenFailure(code = "FORBIDDEN"),
                    )
                }
            }

            "INVALID_ORDER_ID",
            "INVALID_JSON",
            "INVALID_PAYLOAD",
            "UNSUPPORTED_SCHEMA_VERSION",
            "UNKNOWN_EVENT" -> {
                crashReporter.recordNonFatal(
                    throwable = IllegalStateException("Event socket command rejected: ${frame.code}"),
                    contextMap = mapOf(
                        "route" to EVENTS_WS_PATH,
                        "code" to frame.code,
                    ),
                )
                if (target != null) {
                    target.terminalFailed = true
                    target.emitSnapshot(
                        status = TrackingConnectionStatus.FAILED,
                        failure = UnreadableAnswerFailure(),
                    )
                }
            }

            else -> {
                if (target != null) {
                    target.terminalFailed = true
                    target.emitSnapshot(
                        status = TrackingConnectionStatus.FAILED,
                        failure = UnavailableFailure(
                            code = frame.code,
                            retryAfterSeconds = null,
                        ),
                    )
                }
            }
        }
    }

    private fun handleLocationFrameLocked(
        location: CourierLocationUpdate,
        nowMillis: Long,
    ) {
        val matching = subscriptions.values.filter { it.orderNumber == location.orderNumber }
        matching.forEach { sub ->
            if (!sub.seenEventIds.add(location.eventId)) {
                return@forEach
            }
            if (sub.seenEventIds.size > NetworkPolicy.TRACKING_MAX_SEEN_EVENT_IDS) {
                val oldest = sub.seenEventIds.firstOrNull()
                if (oldest != null) {
                    sub.seenEventIds.remove(oldest)
                }
            }

            if (!isNewerOrEqualLocation(location, sub.latestLocation)) {
                return@forEach
            }

            sub.latestLocation = location
            sub.lastPositionReceivedEpochMillis = nowMillis
            sub.lastFrameReceivedEpochMillis = nowMillis
            val previousPoint = sub.trailPoints.lastOrNull()
            if (previousPoint == null ||
                previousPoint.latitude != location.latitude ||
                previousPoint.longitude != location.longitude
            ) {
                sub.trailPoints.add(location)
                if (sub.trailPoints.size > NetworkPolicy.TRACKING_MAX_TRAIL_POINTS) {
                    sub.trailPoints.removeAt(0)
                }
            }

            sub.emitSnapshot(
                status = TrackingConnectionStatus.TRACKING_LIVE,
            )
        }
    }

    private fun handleOrderStatusFrameLocked(
        statusUpdate: OrderStatusUpdateEvent,
        nowMillis: Long,
    ) {
        val matching = subscriptions.values.filter { it.orderNumber == statusUpdate.orderNumber }
        matching.forEach { sub ->
            if (!sub.seenEventIds.add(statusUpdate.eventId)) {
                return@forEach
            }
            if (sub.seenEventIds.size > NetworkPolicy.TRACKING_MAX_SEEN_EVENT_IDS) {
                val oldest = sub.seenEventIds.firstOrNull()
                if (oldest != null) {
                    sub.seenEventIds.remove(oldest)
                }
            }

            val existingSequence = sub.latestStatusUpdate?.sequence
            val incomingSequence = statusUpdate.sequence
            if (existingSequence != null && incomingSequence != null && incomingSequence < existingSequence) {
                return@forEach
            }

            sub.latestStatusUpdate = statusUpdate
            sub.lastFrameReceivedEpochMillis = nowMillis
            val status = if (sub.latestLocation != null) {
                TrackingConnectionStatus.TRACKING_LIVE
            } else {
                TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION
            }
            sub.emitSnapshot(status = status)
        }
    }

    private suspend fun handleClosed(
        generation: Long,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }

            clearActiveSocketStateLocked()
            if (subscriptions.values.none { !it.terminalFailed }) {
                return
            }

            if (sessionExecutionGateway.sessionState.value !is SessionSignedIn) {
                return
            }

            val delayMillis = budgetTracker.nextDelayForFailure(
                nowMillis = clock.nowEpochMillis(),
                jitterFraction = jitterSource.nextFraction(),
            )
            scheduleReconnectAfterDelayLocked(
                delayMillis = delayMillis,
                failure = UnavailableFailure(
                    code = "SOCKET_CLOSED",
                    retryAfterSeconds = null,
                ),
            )
        }
    }

    private suspend fun handleFailure(
        generation: Long,
        failure: WebSocketHandshakeFailure,
    ) {
        stateMutex.withLock {
            if (generation != connectionGeneration) {
                return
            }

            val attemptedToken = connectedAccessToken
            clearActiveSocketStateLocked()
            if (subscriptions.values.none { !it.terminalFailed }) {
                return
            }

            val normalizedCode = failure.errorCode?.trim()?.uppercase()
            when (failure.httpStatus) {
                401 if normalizedCode == "SESSION_REQUIRED" -> {
                    crashReporter.recordNonFatal(
                        throwable = IllegalStateException("Event socket handshake refused with SESSION_REQUIRED"),
                        contextMap = mapOf(
                            "route" to EVENTS_WS_PATH,
                            "code" to "SESSION_REQUIRED",
                            "requestId" to failure.requestId,
                        ),
                    )
                    markAllActiveFailedLocked(
                        status = TrackingConnectionStatus.FAILED,
                        failure = UnauthorizedFailure(
                            code = "SESSION_REQUIRED",
                            requestId = failure.requestId,
                        ),
                    )
                }
                401 if (normalizedCode == "SESSION_ENDED" || normalizedCode == null) -> {
                    if (!renewedForCurrentConnect) {
                        renewedForCurrentConnect = true
                        markAllActiveReconnectingLocked(failure = null)
                        launchRenewAndReconnectLocked(
                            failedAccessToken = attemptedToken,
                            markRenewedForNextConnect = true,
                        )
                    } else {
                        markAllActiveFailedLocked(
                            status = TrackingConnectionStatus.FAILED,
                            failure = UnauthorizedFailure(
                                code = "SESSION_ENDED",
                                requestId = failure.requestId,
                            ),
                        )
                    }
                }
                426 -> {
                    markAllActiveFailedLocked(
                        status = TrackingConnectionStatus.FAILED,
                        failure = UnavailableFailure(
                            code = normalizedCode ?: "WEBSOCKET_REQUIRED",
                            retryAfterSeconds = null,
                            requestId = failure.requestId,
                        ),
                    )
                }
                503 if normalizedCode == "FEATURE_DISABLED" -> {
                    markAllActiveFailedLocked(
                        status = TrackingConnectionStatus.DISABLED_BY_SERVER,
                        failure = UnavailableFailure(
                            code = "FEATURE_DISABLED",
                            retryAfterSeconds = failure.retryAfterSeconds,
                            requestId = failure.requestId,
                        ),
                    )
                }
                429 -> {
                    val minServerMillis = (failure.retryAfterSeconds ?: 0).toLong() * NetworkPolicy.ONE_SECOND_MILLIS
                    val delayMillis = budgetTracker.nextDelayForFailure(
                        nowMillis = clock.nowEpochMillis(),
                        jitterFraction = jitterSource.nextFraction(),
                        minServerDelayMillis = minServerMillis,
                    )
                    scheduleReconnectAfterDelayLocked(
                        delayMillis = delayMillis,
                        failure = RateLimitedFailure(
                            retryAfterSeconds = ((delayMillis + 999L) / 1000L).toInt().coerceAtLeast(1),
                            requestId = failure.requestId,
                        ),
                    )
                }
                in setOf(502, 503, 504) -> {
                    val minServerMillis = (failure.retryAfterSeconds ?: 0).toLong() * NetworkPolicy.ONE_SECOND_MILLIS
                    val delayMillis = budgetTracker.nextDelayForFailure(
                        nowMillis = clock.nowEpochMillis(),
                        jitterFraction = jitterSource.nextFraction(),
                        minServerDelayMillis = minServerMillis,
                    )
                    scheduleReconnectAfterDelayLocked(
                        delayMillis = delayMillis,
                        failure = UnavailableFailure(
                            code = normalizedCode ?: "HTTP_${failure.httpStatus}",
                            retryAfterSeconds = failure.retryAfterSeconds,
                            requestId = failure.requestId,
                        ),
                    )
                }
                else -> {
                    val delayMillis = budgetTracker.nextDelayForFailure(
                        nowMillis = clock.nowEpochMillis(),
                        jitterFraction = jitterSource.nextFraction(),
                    )
                    val mappedFailure = if (failure.isTransportError) {
                        NetworkFailure(requestId = failure.requestId)
                    } else {
                        val fallbackStatus = failure.httpStatus ?: 0
                        UnavailableFailure(
                            code = normalizedCode ?: "HTTP_$fallbackStatus",
                            retryAfterSeconds = failure.retryAfterSeconds,
                            requestId = failure.requestId,
                        )
                    }
                    scheduleReconnectAfterDelayLocked(
                        delayMillis = delayMillis,
                        failure = mappedFailure,
                    )
                }
            }
        }
    }

    private fun launchRenewAndReconnectLocked(
        failedAccessToken: String?,
        markRenewedForNextConnect: Boolean,
    ) {
        renewAndConnectJob?.cancel()
        reconnectJob?.cancel()
        reconnectJob = null
        renewAndConnectJob = applicationScope.launch {
            val renewResult = sessionExecutionGateway.renewSession(
                failedAccessToken = failedAccessToken,
            )
            stateMutex.withLock {
                renewAndConnectJob = null
                if (subscriptions.values.none { !it.terminalFailed }) {
                    return@withLock
                }

                when (renewResult) {
                    is Ok -> {
                        renewedForCurrentConnect = markRenewedForNextConnect
                        startConnectAttemptLocked(
                            session = renewResult.value,
                            resetRenewGuard = false,
                        )
                    }

                    is Err -> {
                        if (renewResult.failure is UnauthorizedFailure) {
                            markAllActiveFailedLocked(
                                status = TrackingConnectionStatus.FAILED,
                                failure = renewResult.failure,
                            )
                        } else {
                            val delayMillis = budgetTracker.nextDelayForFailure(
                                nowMillis = clock.nowEpochMillis(),
                                jitterFraction = jitterSource.nextFraction(),
                            )
                            scheduleReconnectAfterDelayLocked(
                                delayMillis = delayMillis,
                                failure = renewResult.failure,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun scheduleReconnectAfterDelayLocked(
        delayMillis: Long,
        failure: Failure?,
    ) {
        reconnectJob?.cancel()
        markAllActiveReconnectingLocked(failure = failure)
        reconnectJob = applicationScope.launch {
            delay(delayMillis.milliseconds)
            stateMutex.withLock {
                reconnectJob = null
                if (isSocketOpen || isConnecting || renewAndConnectJob != null) {
                    return@withLock
                }
                if (subscriptions.values.none { !it.terminalFailed }) {
                    return@withLock
                }
                val currentState = sessionExecutionGateway.sessionState.value
                if (currentState is SessionSignedIn) {
                    startConnectAttemptLocked(
                        session = currentState.session,
                        resetRenewGuard = true,
                    )
                }
            }
        }
    }

    private fun scheduleResubscribeForOrderLocked(
        orderId: OrderId,
        generation: Long,
        delayMillis: Long,
    ) {
        applicationScope.launch {
            delay(delayMillis.milliseconds)
            stateMutex.withLock {
                if (generation != connectionGeneration || !isSocketOpen) {
                    return@withLock
                }
                val sub = subscriptions[orderId] ?: return@withLock
                if (sub.terminalFailed || sub.acknowledged || sub.pendingSubscribeRequestId != null) {
                    return@withLock
                }
                if (isConnectedTokenExpired()) {
                    val staleToken = connectedAccessToken
                    closeConnectionLocked(
                        closeCode = CLOSE_NORMAL,
                        closeReason = "TOKEN_EXPIRED",
                        clearReconnect = true,
                    )
                    markAllActiveReconnectingLocked(failure = null)
                    launchRenewAndReconnectLocked(
                        failedAccessToken = staleToken,
                        markRenewedForNextConnect = true,
                    )
                } else {
                    sendSubscribeLocked(sub)
                }
            }
        }
    }

    private fun startHeartbeatLocked(
        generation: Long,
    ) {
        heartbeatJob?.cancel()
        heartbeatJob = applicationScope.launch {
            while (true) {
                delay(NetworkPolicy.TRACKING_PING_INTERVAL_MILLIS.milliseconds)
                val pingRequestId: String = stateMutex.withLock {
                    if (generation != connectionGeneration || !isSocketOpen) {
                        return@launch
                    }
                    val handle = activeHandle ?: return@launch
                    val requestId = requestIdGenerator.newRequestId()
                    awaitingPongRequestId = requestId
                    pingSentAtEpochMillis = clock.nowEpochMillis()
                    val sent = handle.sendText(
                        frameParser.encodePing(requestId = requestId),
                    )
                    if (!sent) {
                        handleHeartbeatTimeoutLocked()
                        return@launch
                    }
                    requestId
                }

                delay(NetworkPolicy.TRACKING_PONG_TIMEOUT_MILLIS.milliseconds)
                stateMutex.withLock {
                    if (generation != connectionGeneration || !isSocketOpen) {
                        return@launch
                    }

                    val frameArrivedAfterPing = lastInboundFrameEpochMillis >= pingSentAtEpochMillis
                    val commandAwaitingAck = pendingCommandRequestIds.isNotEmpty()
                    if (awaitingPongRequestId == pingRequestId && !frameArrivedAfterPing && !commandAwaitingAck) {
                        handleHeartbeatTimeoutLocked()
                        return@launch
                    }

                    if (awaitingPongRequestId == pingRequestId) {
                        awaitingPongRequestId = null
                    }
                }
            }
        }
    }

    private fun handleHeartbeatTimeoutLocked() {
        val handle = activeHandle
        clearActiveSocketStateLocked()
        handle?.cancel()
        if (subscriptions.values.none { !it.terminalFailed }) {
            return
        }
        val delayMillis = budgetTracker.nextDelayForFailure(
            nowMillis = clock.nowEpochMillis(),
            jitterFraction = jitterSource.nextFraction(),
        )
        scheduleReconnectAfterDelayLocked(
            delayMillis = delayMillis,
            failure = NetworkFailure(),
        )
    }

    private fun sendSubscribeLocked(
        sub: TrackedOrderSubscription,
    ) {
        val handle = activeHandle ?: return
        val requestId = requestIdGenerator.newRequestId()
        sub.pendingSubscribeRequestId = requestId
        sub.acknowledged = false
        pendingCommandRequestIds.add(requestId)
        sub.emitSnapshot(
            status = TrackingConnectionStatus.SUBSCRIBING,
        )
        handle.sendText(
            frameParser.encodeSubscribe(
                requestId = requestId,
                orderId = sub.orderId,
            )
        )
    }

    private fun closeConnectionLocked(
        closeCode: Int,
        closeReason: String,
        clearReconnect: Boolean,
    ) {
        connectionGeneration += 1
        val handle = activeHandle
        clearActiveSocketStateLocked()
        if (clearReconnect) {
            reconnectJob?.cancel()
            reconnectJob = null
            renewAndConnectJob?.cancel()
            renewAndConnectJob = null
        }
        handle?.close(closeCode, closeReason)
    }

    private fun clearActiveSocketStateLocked() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeHandle = null
        isSocketOpen = false
        isConnecting = false
        connectedAccessToken = null
        connectedTokenExpiresAtEpochSeconds = 0L
        awaitingPongRequestId = null
        pendingCommandRequestIds.clear()
    }

    private fun markAllActiveReconnectingLocked(
        failure: Failure?,
    ) {
        subscriptions.values.filter { !it.terminalFailed }.forEach { sub ->
            sub.acknowledged = false
            sub.pendingSubscribeRequestId = null
            sub.emitSnapshot(
                status = TrackingConnectionStatus.RECONNECTING,
                failure = failure,
            )
        }
    }

    private fun markAllActiveFailedLocked(
        status: TrackingConnectionStatus,
        failure: Failure,
    ) {
        subscriptions.values.filter { !it.terminalFailed }.forEach { sub ->
            sub.acknowledged = false
            sub.pendingSubscribeRequestId = null
            sub.terminalFailed = true
            sub.emitSnapshot(
                status = status,
                failure = failure,
            )
        }
    }

    private fun findSubscriptionForAckLocked(
        frame: EventSocketAckFrame,
    ): TrackedOrderSubscription? {
        if (frame.orderId != null) {
            val byId = subscriptions[frame.orderId]
            if (byId != null) {
                return byId
            }
        }
        if (frame.requestId != null) {
            return subscriptions.values.firstOrNull { it.pendingSubscribeRequestId == frame.requestId }
        }
        return null
    }

    private fun isConnectedTokenExpired(): Boolean {
        return connectedTokenExpiresAtEpochSeconds <= 0L ||
            clock.nowEpochSeconds() >= connectedTokenExpiresAtEpochSeconds
    }

    private fun resolveEffectiveExpirySeconds(
        session: StoredSession,
    ): Long {
        val jwtExp = jwtExpiryExtractor.extractExpiryEpochSeconds(session.accessToken)
        return if (jwtExp != null) {
            minOf(session.expiresAtEpochSeconds, jwtExp)
        } else {
            session.expiresAtEpochSeconds
        }
    }

    private fun computeHandshakeWindowWaitLocked(
        nowMillis: Long,
    ): Long {
        val recentCount = budgetTracker.recentAttemptCount(nowMillis)
        return if (recentCount >= NetworkPolicy.TRACKING_MAX_HANDSHAKES_PER_MINUTE) {
            budgetTracker.minimumWaitBeforeNextHandshake(nowMillis)
        } else {
            0L
        }
    }

    private fun isNewerOrEqualLocation(
        incoming: CourierLocationUpdate,
        existing: CourierLocationUpdate?,
    ): Boolean {
        if (existing == null) {
            return true
        }
        val incomingMillis = incoming.recordedAtEpochMillis
        val existingMillis = existing.recordedAtEpochMillis
        if (incomingMillis != null && existingMillis != null) {
            return incomingMillis >= existingMillis
        }
        return incoming.recordedAt >= existing.recordedAt
    }

    companion object {
        private const val EVENTS_WS_PATH = "/ws/v1/events"
        private const val CLOSE_NORMAL = 1000
        private const val MAX_UPSTREAM_SUBSCRIBE_RETRIES = 2
    }
}
