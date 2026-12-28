package com.kinetix.shop.models.tracking

enum class TrackingConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    SUBSCRIBING,
    SUBSCRIBED_WAITING_POSITION,
    TRACKING_LIVE,
    RECONNECTING,
    SUSPENDED_ORDER_INACTIVE,
    DISABLED_BY_SERVER,
    FAILED,
}
