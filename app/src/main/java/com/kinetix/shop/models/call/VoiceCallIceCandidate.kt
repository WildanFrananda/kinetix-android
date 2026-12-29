package com.kinetix.shop.models.call

data class VoiceCallIceCandidate(
    val candidate: String,
    val sdpMid: String,
    val sdpMlineIndex: Int,
)
