package com.kinetix.shop.fakes

import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.services.realtime.WebSocketConnectionHandle
import com.kinetix.shop.services.realtime.WebSocketTransport
import com.kinetix.shop.services.realtime.WebSocketTransportListener

class FakeWebSocketTransport(
    private val clock: Clock,
) : WebSocketTransport {
    val connections = mutableListOf<FakeWebSocketConnectionRecord>()

    override fun connect(
        url: String,
        accessToken: String,
        requestId: String,
        listener: WebSocketTransportListener,
    ): WebSocketConnectionHandle {
        val handle = FakeWebSocketHandle()
        connections.add(
            FakeWebSocketConnectionRecord(
                url = url,
                accessToken = accessToken,
                requestId = requestId,
                listener = listener,
                handle = handle,
                connectedAtMillis = clock.nowEpochMillis(),
            )
        )
        return handle
    }
}
