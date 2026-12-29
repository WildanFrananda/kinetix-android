package com.kinetix.shop.models.call

import kotlinx.collections.immutable.ImmutableList

data class VoiceCallSnapshot(
    val call: VoiceCallRecord,
    val sdpOffer: String?,
    val pendingIceCandidates: ImmutableList<VoiceCallIceCandidate>,
    val ringExpiresAtEpochMillis: Long,
)
