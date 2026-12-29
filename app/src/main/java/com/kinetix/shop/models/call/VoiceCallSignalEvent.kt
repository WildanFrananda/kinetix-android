package com.kinetix.shop.models.call

data class VoiceCallSignalEvent(
    val kind: VoiceCallEventKind,
    val call: VoiceCallRecord,
    val fromSessionId: String,
    val targetSessionId: String,
    val sdp: String?,
    val iceCandidate: VoiceCallIceCandidate?,
    val expiresAtEpochMillis: Long,
)
