package com.kinetix.shop.repositories.tracking

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.services.realtime.EdgeEventSocketClient
import com.kinetix.shop.services.realtime.TrackingStreamState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class TrackingRepositoryImpl @Inject constructor(
    private val eventSocketClient: EdgeEventSocketClient,
) : TrackingRepository {
    override fun observeOrderTracking(
        orderId: OrderId,
        orderNumber: OrderNumber,
    ): Flow<TrackingStreamState> {
        return eventSocketClient.observeOrder(
            orderId = orderId,
            orderNumber = orderNumber,
        )
    }

    override fun disconnectAll() {
        eventSocketClient.disconnectAll()
    }
}
