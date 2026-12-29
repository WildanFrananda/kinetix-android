package com.kinetix.shop.viewmodels.tracking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.repositories.tracking.TrackingRepository
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.state.tracking.LiveTrackingActiveUiState
import com.kinetix.shop.state.tracking.LiveTrackingDisabledUiState
import com.kinetix.shop.state.tracking.LiveTrackingErrorUiState
import com.kinetix.shop.state.tracking.LiveTrackingLoadingUiState
import com.kinetix.shop.state.tracking.LiveTrackingUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class LiveTrackingViewModel @Inject constructor(
    private val orderRepository: OrderRepository,
    private val trackingRepository: TrackingRepository,
    private val featureFlagProvider: FeatureFlagProvider,
    private val clock: Clock,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow<LiveTrackingUiState>(LiveTrackingLoadingUiState)
    val uiState: StateFlow<LiveTrackingUiState> = mutableState.asStateFlow()

    private val activeOrderId: OrderId? = savedStateHandle
        .get<String>("orderId")
        ?.takeIf { it.isNotBlank() }
        ?.let { OrderId(it) }

    private var isScreenStarted: Boolean = false
    private var stateGeneration: Long = 0L
    private var loadJob: Job? = null
    private var socketJob: Job? = null
    private var orderPollJob: Job? = null
    private var silenceWatchdogJob: Job? = null
    private var lastObservedPositionMillis: Long? = null
    private var lastObservedStatusEventId: String? = null

    fun onScreenStarted() {
        if (isScreenStarted) {
            return
        }

        isScreenStarted = true
        val targetOrderId = activeOrderId
        if (targetOrderId == null) {
            mutableState.value = LiveTrackingErrorUiState(
                failure = NotFoundFailure(code = "ORDER_NOT_FOUND"),
            )
            return
        }

        if (!featureFlagProvider.isLiveTrackingEnabled()) {
            stopActiveTrackingLocked()
            mutableState.value = LiveTrackingDisabledUiState
            return
        }

        val showSkeleton = mutableState.value !is LiveTrackingActiveUiState
        loadOrderAndAttach(
            orderId = targetOrderId,
            showSkeleton = showSkeleton,
            forceRestartSocket = true,
        )
    }

    fun onScreenStopped() {
        isScreenStarted = false
        stateGeneration += 1
        loadJob?.cancel()
        loadJob = null
        stopActiveTrackingLocked()

        val active = mutableState.value as? LiveTrackingActiveUiState
        if (active != null && isTrackableStatus(active.order.status)) {
            mutableState.value = active.copy(
                connectionStatus = TrackingConnectionStatus.DISCONNECTED,
                isRefreshingOrder = false,
            )
        }
    }

    fun refresh() {
        if (!isScreenStarted) {
            return
        }

        val targetOrderId = activeOrderId ?: return
        loadJob?.cancel()
        val generation = ++stateGeneration
        val existing = mutableState.value as? LiveTrackingActiveUiState
        if (existing != null) {
            mutableState.value = existing.copy(
                isRefreshingOrder = true,
                orderRefreshFailure = null,
            )
        } else {
            mutableState.value = LiveTrackingLoadingUiState
        }

        loadJob = viewModelScope.launch {
            featureFlagProvider.refreshFlags()
            if (generation != stateGeneration || !isScreenStarted) {
                return@launch
            }

            if (!featureFlagProvider.isLiveTrackingEnabled()) {
                stopActiveTrackingLocked()
                mutableState.value = LiveTrackingDisabledUiState
                return@launch
            }

            fetchOrderAndReconcile(
                orderId = targetOrderId,
                generation = generation,
                forceRestartSocket = true,
                showSkeletonOnError = existing == null,
            )
        }
    }

    override fun onCleared() {
        onScreenStopped()
    }

    private fun loadOrderAndAttach(
        orderId: OrderId,
        showSkeleton: Boolean,
        forceRestartSocket: Boolean,
    ) {
        loadJob?.cancel()
        val generation = ++stateGeneration
        val existing = mutableState.value as? LiveTrackingActiveUiState
        if (showSkeleton || existing == null) {
            mutableState.value = LiveTrackingLoadingUiState
        } else {
            mutableState.value = existing.copy(
                isRefreshingOrder = true,
                orderRefreshFailure = null,
            )
        }

        loadJob = viewModelScope.launch {
            fetchOrderAndReconcile(
                orderId = orderId,
                generation = generation,
                forceRestartSocket = forceRestartSocket,
                showSkeletonOnError = showSkeleton || existing == null,
            )
        }
    }

    private suspend fun fetchOrderAndReconcile(
        orderId: OrderId,
        generation: Long,
        forceRestartSocket: Boolean,
        showSkeletonOnError: Boolean,
    ) {
        val result = orderRepository.getOrder(orderId)
        if (generation != stateGeneration || !isScreenStarted) {
            return
        }

        val existing = mutableState.value as? LiveTrackingActiveUiState
        when (result) {
            is Ok -> {
                applyFreshOrder(
                    order = result.value,
                    generation = generation,
                    forceRestartSocket = forceRestartSocket,
                )
            }

            is Err -> {
                if (existing != null && !showSkeletonOnError) {
                    mutableState.value = existing.copy(
                        isRefreshingOrder = false,
                        orderRefreshFailure = result.failure,
                    )
                } else {
                    stopActiveTrackingLocked()
                    mutableState.value = LiveTrackingErrorUiState(
                        failure = result.failure,
                    )
                }
            }
        }
    }

    private fun applyFreshOrder(
        order: PlacedOrder,
        generation: Long,
        forceRestartSocket: Boolean,
    ) {
        val existing = mutableState.value as? LiveTrackingActiveUiState
        val nowMillis = clock.nowEpochMillis()
        if (!isTrackableStatus(order.status)) {
            stopActiveTrackingLocked()
            mutableState.value = LiveTrackingActiveUiState(
                order = order,
                connectionStatus = TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE,
                latestLocation = existing?.latestLocation,
                trailPoints = existing?.trailPoints ?: persistentListOf(),
                lastSyncedEpochMillis = nowMillis,
                isRefreshingOrder = false,
                streamFailure = null,
                orderRefreshFailure = null,
                latestMilestone = existing?.latestMilestone,
            )
            return
        }

        val initialStatus = if (forceRestartSocket || socketJob == null) {
            TrackingConnectionStatus.CONNECTING
        } else {
            existing?.connectionStatus ?: TrackingConnectionStatus.CONNECTING
        }

        mutableState.value = LiveTrackingActiveUiState(
            order = order,
            connectionStatus = initialStatus,
            latestLocation = existing?.latestLocation,
            trailPoints = existing?.trailPoints ?: persistentListOf(),
            lastSyncedEpochMillis = nowMillis,
            isRefreshingOrder = false,
            streamFailure = if (forceRestartSocket) null else existing?.streamFailure,
            orderRefreshFailure = null,
            latestMilestone = existing?.latestMilestone,
        )

        if (forceRestartSocket || socketJob == null || socketJob?.isActive != true) {
            startSocketCollection(
                order = order,
                generation = generation,
            )
        }
        if (orderPollJob == null || orderPollJob?.isActive != true) {
            startOrderStatusPolling(
                orderId = order.id,
                generation = generation,
            )
        }
    }

    private fun startSocketCollection(
        order: PlacedOrder,
        generation: Long,
    ) {
        socketJob?.cancel()
        silenceWatchdogJob?.cancel()
        silenceWatchdogJob = null
        lastObservedPositionMillis = null

        socketJob = viewModelScope.launch {
            trackingRepository.observeOrderTracking(
                orderId = order.id,
                orderNumber = order.orderNumber,
            ).collect { streamState ->
                if (generation != stateGeneration || !isScreenStarted) {
                    return@collect
                }

                val current = mutableState.value as? LiveTrackingActiveUiState ?: return@collect
                if (!isTrackableStatus(current.order.status)) {
                    stopActiveTrackingLocked()
                    return@collect
                }

                val mergedLocation = streamState.latestLocation ?: current.latestLocation
                val mergedTrail = if (streamState.trailPoints.isNotEmpty()) {
                    streamState.trailPoints.toImmutableList()
                } else {
                    current.trailPoints
                }
                val mergedMilestone = streamState.latestStatusUpdate ?: current.latestMilestone

                val syncedMillis = streamState.lastFrameReceivedEpochMillis ?: current.lastSyncedEpochMillis
                mutableState.value = current.copy(
                    connectionStatus = streamState.connectionStatus,
                    latestLocation = mergedLocation,
                    trailPoints = mergedTrail,
                    lastSyncedEpochMillis = syncedMillis,
                    streamFailure = streamState.failure,
                    latestMilestone = mergedMilestone,
                )

                val incomingStatus = streamState.latestStatusUpdate
                if (incomingStatus != null && incomingStatus.eventId != lastObservedStatusEventId) {
                    lastObservedStatusEventId = incomingStatus.eventId
                    if (incomingStatus.milestone.isTerminal) {
                        viewModelScope.launch {
                            reconcileOrderStatus(
                                orderId = current.order.id,
                                generation = generation,
                            )
                        }
                    }
                }

                val receivedAtMillis = streamState.lastPositionReceivedEpochMillis
                if (receivedAtMillis != null && receivedAtMillis != lastObservedPositionMillis) {
                    lastObservedPositionMillis = receivedAtMillis
                    armSilenceReconciliationWatchdog(
                        orderId = current.order.id,
                        generation = generation,
                    )
                }
            }
        }
    }

    private fun startOrderStatusPolling(
        orderId: OrderId,
        generation: Long,
    ) {
        orderPollJob?.cancel()
        orderPollJob = viewModelScope.launch {
            while (isActive && generation == stateGeneration && isScreenStarted) {
                delay(NetworkPolicy.TRACKING_ORDER_POLL_INTERVAL_MILLIS.milliseconds)
                if (generation != stateGeneration || !isScreenStarted) {
                    return@launch
                }
                reconcileOrderStatus(
                    orderId = orderId,
                    generation = generation,
                )
            }
        }
    }

    private fun armSilenceReconciliationWatchdog(
        orderId: OrderId,
        generation: Long,
    ) {
        silenceWatchdogJob?.cancel()
        silenceWatchdogJob = viewModelScope.launch {
            delay(NetworkPolicy.TRACKING_SILENCE_RECONCILE_MILLIS.milliseconds)
            if (generation != stateGeneration || !isScreenStarted) {
                return@launch
            }
            reconcileOrderStatus(
                orderId = orderId,
                generation = generation,
            )
        }
    }

    private suspend fun reconcileOrderStatus(
        orderId: OrderId,
        generation: Long,
    ) {
        val result = orderRepository.getOrder(orderId)
        if (generation != stateGeneration || !isScreenStarted) {
            return
        }

        val current = mutableState.value as? LiveTrackingActiveUiState ?: return
        when (result) {
            is Ok -> {
                val freshOrder = result.value
                val nowMillis = clock.nowEpochMillis()
                if (!isTrackableStatus(freshOrder.status)) {
                    stopActiveTrackingLocked()
                    mutableState.value = current.copy(
                        order = freshOrder,
                        connectionStatus = TrackingConnectionStatus.SUSPENDED_ORDER_INACTIVE,
                        lastSyncedEpochMillis = nowMillis,
                        isRefreshingOrder = false,
                        streamFailure = null,
                        orderRefreshFailure = null,
                    )
                } else {
                    mutableState.value = current.copy(
                        order = freshOrder,
                        lastSyncedEpochMillis = nowMillis,
                        isRefreshingOrder = false,
                        orderRefreshFailure = null,
                    )
                }
            }

            is Err -> {
                mutableState.value = current.copy(
                    isRefreshingOrder = false,
                    orderRefreshFailure = result.failure,
                )
            }
        }
    }

    private fun stopActiveTrackingLocked() {
        socketJob?.cancel()
        socketJob = null
        orderPollJob?.cancel()
        orderPollJob = null
        silenceWatchdogJob?.cancel()
        silenceWatchdogJob = null
        lastObservedPositionMillis = null
        lastObservedStatusEventId = null
    }

    private fun isTrackableStatus(
        status: OrderStatus,
    ): Boolean {
        return status == OrderStatus.PAID || status == OrderStatus.PROCESSING_FULFILLMENT
    }
}
