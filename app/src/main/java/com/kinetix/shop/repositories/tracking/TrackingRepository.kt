package com.kinetix.shop.repositories.tracking

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.services.realtime.TrackingStreamState
import kotlinx.coroutines.flow.Flow

interface TrackingRepository {
    fun observeOrderTracking(
        orderId: OrderId,
        orderNumber: OrderNumber,
    ): Flow<TrackingStreamState>

    fun disconnectAll()
}
