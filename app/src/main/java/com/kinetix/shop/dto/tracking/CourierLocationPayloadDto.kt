package com.kinetix.shop.dto.tracking

import kotlinx.serialization.Serializable

@Serializable
data class CourierLocationPayloadDto(
    val driverId: Long,
    val latitude: Double,
    val longitude: Double,
    val bearingDeg: Double? = null,
    val speedKmh: Double? = null,
    val recordedAt: String,
)
