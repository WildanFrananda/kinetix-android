package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import kotlinx.coroutines.flow.MutableStateFlow

class TrackedOrderSubscription(
    val orderId: OrderId,
    var orderNumber: OrderNumber,
    val stateFlow: MutableStateFlow<TrackingStreamState>,
) {
    val subscriberIds = mutableSetOf<Long>()
    val seenEventIds = LinkedHashSet<String>()
    val trailPoints = mutableListOf<CourierLocationUpdate>()
    var latestLocation: CourierLocationUpdate? = null
    var latestStatusUpdate: OrderStatusUpdateEvent? = null
    var lastPositionReceivedEpochMillis: Long? = null
    var lastFrameReceivedEpochMillis: Long? = null
    var acknowledged: Boolean = false
    var pendingSubscribeRequestId: String? = null
    var upstreamRetryCount: Int = 0
    var terminalFailed: Boolean = false

    fun hasSubscribers(): Boolean {
        return subscriberIds.isNotEmpty()
    }

    fun emitSnapshot(
        status: TrackingConnectionStatus,
        failure: Failure? = null,
    ) {
        stateFlow.value = TrackingStreamState(
            connectionStatus = status,
            orderNumber = orderNumber,
            latestLocation = latestLocation,
            trailPoints = trailPoints.toList(),
            lastPositionReceivedEpochMillis = lastPositionReceivedEpochMillis,
            lastFrameReceivedEpochMillis = lastFrameReceivedEpochMillis,
            failure = failure,
            latestStatusUpdate = latestStatusUpdate,
        )
    }
}
