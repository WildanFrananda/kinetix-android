package com.kinetix.shop.fakes

import com.kinetix.shop.services.realtime.WebSocketConnectionHandle

class FakeWebSocketHandle : WebSocketConnectionHandle {
    val sentTexts = mutableListOf<String>()
    val closeCalls = mutableListOf<Pair<Int, String>>()
    var cancelCalls: Int = 0
    var sendSucceeds: Boolean = true

    override fun sendText(
        text: String,
    ): Boolean {
        if (!sendSucceeds) {
            return false
        }
        sentTexts.add(text)
        return true
    }

    override fun close(
        code: Int,
        reason: String,
    ) {
        closeCalls.add(code to reason)
    }

    override fun cancel() {
        cancelCalls += 1
    }
}
