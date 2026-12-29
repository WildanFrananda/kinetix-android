package com.kinetix.shop.models.call

enum class VoiceCallEventKind {
    UNSPECIFIED,
    INCOMING,
    RINGING,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    ENDED,
    ICE_CANDIDATE,
    ANSWERED_ELSEWHERE,
}
