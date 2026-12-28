package com.kinetix.shop.models.tracking

import com.kinetix.shop.models.ids.OrderNumber

data class CourierLocationUpdate(
    val eventId: String,
    val orderNumber: OrderNumber,
    val driverId: Long,
    val latitude: Double,
    val longitude: Double,
    val bearingDeg: Double?,
    val speedKmh: Double?,
    val recordedAt: String,
    val recordedAtEpochMillis: Long?,
)
