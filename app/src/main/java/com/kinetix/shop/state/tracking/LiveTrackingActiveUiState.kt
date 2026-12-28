package com.kinetix.shop.state.tracking

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.tracking.CourierLocationUpdate
import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent
import com.kinetix.shop.models.tracking.TrackingConnectionStatus

data class LiveTrackingActiveUiState(
    val order: PlacedOrder,
    val connectionStatus: TrackingConnectionStatus,
    val latestLocation: CourierLocationUpdate?,
    val trailPoints: List<CourierLocationUpdate>,
    val lastSyncedEpochMillis: Long?,
    val isRefreshingOrder: Boolean,
    val streamFailure: Failure?,
    val orderRefreshFailure: Failure?,
    val latestMilestone: OrderStatusUpdateEvent? = null,
) : LiveTrackingUiState
