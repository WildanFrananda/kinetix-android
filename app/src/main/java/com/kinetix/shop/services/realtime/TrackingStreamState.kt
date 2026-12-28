package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import com.kinetix.shop.models.tracking.TrackingConnectionStatus

data class TrackingStreamState(
    val connectionStatus: TrackingConnectionStatus,
    val orderNumber: OrderNumber?,
    val latestLocation: CourierLocationUpdate?,
    val trailPoints: List<CourierLocationUpdate>,
    val lastPositionReceivedEpochMillis: Long?,
    val lastFrameReceivedEpochMillis: Long?,
    val failure: Failure?,
    val latestStatusUpdate: OrderStatusUpdateEvent? = null,
)
