package com.kinetix.shop.state.call

enum class VoiceCallPhase {
    PERMISSION_REQUIRED,
    PREPARING,
    OUTGOING_DIALING,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDED,
}
