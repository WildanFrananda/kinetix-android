package com.kinetix.shop.services.realtime

import com.kinetix.shop.models.tracking.OrderStatusUpdateEvent

data class EventSocketOrderStatusFrame(
    val statusUpdate: OrderStatusUpdateEvent,
) : EventSocketParsedFrame
