package com.kinetix.shop.services.realtime

import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber

data class EventSocketAckFrame(
    val requestId: String?,
    val subscribed: Boolean,
    val unsubscribed: Boolean,
    val orderId: OrderId?,
    val orderNumber: OrderNumber?,
) : EventSocketParsedFrame
