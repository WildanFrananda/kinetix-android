package com.kinetix.shop.services.realtime

interface WebSocketConnectionHandle {
    fun sendText(
        text: String,
    ): Boolean

    fun close(
        code: Int,
        reason: String,
    )

    fun cancel()
}
