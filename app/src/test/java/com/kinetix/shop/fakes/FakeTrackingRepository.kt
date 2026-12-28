package com.kinetix.shop.fakes

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import com.kinetix.shop.repositories.tracking.TrackingRepository
import com.kinetix.shop.services.realtime.TrackingStreamState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

class FakeTrackingRepository : TrackingRepository {
    private val flows = linkedMapOf<OrderId, MutableStateFlow<TrackingStreamState>>()
    val observedOrders = mutableListOf<Pair<OrderId, OrderNumber>>()
    var activeObservationCount: Int = 0
    var totalObservationCount: Int = 0
    var disconnectAllCalls: Int = 0

    override fun observeOrderTracking(
        orderId: OrderId,
        orderNumber: OrderNumber,
    ): Flow<TrackingStreamState> = flow {
        totalObservationCount += 1
        activeObservationCount += 1
        observedOrders.add(orderId to orderNumber)
        val stateFlow = flows.getOrPut(orderId) {
            MutableStateFlow(
                TrackingStreamState(
                    connectionStatus = TrackingConnectionStatus.CONNECTING,
                    orderNumber = orderNumber,
                    latestLocation = null,
                    trailPoints = emptyList(),
                    lastPositionReceivedEpochMillis = null,
                    lastFrameReceivedEpochMillis = null,
                    failure = null,
                )
            )
        }
        try {
            stateFlow.collect { snapshot ->
                emit(snapshot)
            }
        } finally {
            activeObservationCount = (activeObservationCount - 1).coerceAtLeast(0)
        }
    }

    override fun disconnectAll() {
        disconnectAllCalls += 1
    }

    fun emitState(
        orderId: OrderId,
        state: TrackingStreamState,
    ) {
        val existing = flows[orderId]
        if (existing != null) {
            existing.value = state
        } else {
            flows[orderId] = MutableStateFlow(state)
        }
    }
}
