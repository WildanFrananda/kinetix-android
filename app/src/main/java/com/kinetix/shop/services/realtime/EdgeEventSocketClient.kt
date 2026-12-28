package com.kinetix.shop.services.realtime

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import kotlinx.coroutines.flow.Flow

interface EdgeEventSocketClient {
    fun observeOrder(
        orderId: OrderId,
        orderNumber: OrderNumber,
    ): Flow<TrackingStreamState>

    fun disconnectAll()
}
