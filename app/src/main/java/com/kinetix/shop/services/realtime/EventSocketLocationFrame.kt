package com.kinetix.shop.services.realtime

import com.kinetix.shop.models.tracking.CourierLocationUpdate

data class EventSocketLocationFrame(
    val location: CourierLocationUpdate,
) : EventSocketParsedFrame
