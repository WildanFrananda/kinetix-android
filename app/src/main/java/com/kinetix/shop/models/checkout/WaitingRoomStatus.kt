package com.kinetix.shop.models.checkout

data class WaitingRoomStatus(
    val active: Boolean,
    val admitted: Boolean,
    val position: Int?,
    val ahead: Int?,
    val totalQueued: Int?,
    val pollAfterSeconds: Int,
    val expiresInSeconds: Int?,
)
