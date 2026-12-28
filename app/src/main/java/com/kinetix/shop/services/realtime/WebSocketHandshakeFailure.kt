package com.kinetix.shop.services.realtime

data class WebSocketHandshakeFailure(
    val httpStatus: Int?,
    val errorCode: String?,
    val retryAfterSeconds: Int?,
    val requestId: String,
    val isTransportError: Boolean,
)
