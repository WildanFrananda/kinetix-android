package com.kinetix.shop.models.call

import kotlinx.collections.immutable.ImmutableList

data class VoiceCallIceConfig(
    val iceServers: ImmutableList<VoiceCallIceServer>,
    val transportPolicy: VoiceCallIceTransportPolicy,
    val expiresAtEpochMillis: Long,
    val ttlSeconds: Int,
)
