package com.kinetix.shop.models.notification

enum class PushRegistrationStatus {
    NOT_CONFIGURED,
    UNREGISTERED,
    REGISTERED,
    VERIFICATION_PENDING,
    RATE_LIMITED,
    UNAVAILABLE,
    REJECTED,
}
