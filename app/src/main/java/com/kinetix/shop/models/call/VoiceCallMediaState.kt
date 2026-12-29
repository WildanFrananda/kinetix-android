package com.kinetix.shop.models.call

enum class VoiceCallMediaState {
    IDLE,
    INITIALIZING,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
    CLOSED,
}
