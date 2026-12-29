package com.kinetix.shop.models.call

enum class VoiceCallState {
    UNSPECIFIED,
    INITIATED,
    RINGING,
    ACTIVE,
    ENDED,
    REJECTED,
    CANCELLED,
    MISSED,
    BUSY,
    FAILED;

    val isTerminal: Boolean
        get() = when (this) {
            ENDED,
            REJECTED,
            CANCELLED,
            MISSED,
            BUSY,
            FAILED -> true
            else -> false
        }
}
