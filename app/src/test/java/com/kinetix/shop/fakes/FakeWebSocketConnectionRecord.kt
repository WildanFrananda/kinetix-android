package com.kinetix.shop.fakes

import com.kinetix.shop.services.realtime.WebSocketTransportListener

data class FakeWebSocketConnectionRecord(
    val url: String,
    val accessToken: String,
    val requestId: String,
    val listener: WebSocketTransportListener,
    val handle: FakeWebSocketHandle,
    val connectedAtMillis: Long,
)
