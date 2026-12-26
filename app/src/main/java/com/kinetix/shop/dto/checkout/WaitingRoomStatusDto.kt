package com.kinetix.shop.dto.checkout

import kotlinx.serialization.Serializable

@Serializable
data class WaitingRoomStatusDto(
    val active: Boolean,
    val admitted: Boolean,
    val position: Int? = null,
    val ahead: Int? = null,
    val totalQueued: Int? = null,
    val pollAfterSeconds: Int? = null,
    val expiresInSeconds: Int? = null,
)
