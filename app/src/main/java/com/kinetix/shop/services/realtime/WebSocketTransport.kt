package com.kinetix.shop.services.realtime

interface WebSocketTransport {
    fun connect(
        url: String,
        accessToken: String,
        requestId: String,
        listener: WebSocketTransportListener,
    ): WebSocketConnectionHandle
}
