package com.kinetix.shop.services.realtime

interface WebSocketTransportListener {
    fun onOpen(
        handle: WebSocketConnectionHandle,
    )

    fun onMessage(
        text: String,
    )

    fun onClosing(
        code: Int,
        reason: String,
    )

    fun onClosed(
        code: Int,
        reason: String,
    )

    fun onFailure(
        failure: WebSocketHandshakeFailure,
    )
}
