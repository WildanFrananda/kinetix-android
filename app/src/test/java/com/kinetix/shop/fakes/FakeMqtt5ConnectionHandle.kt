package com.kinetix.shop.fakes

import com.kinetix.shop.services.chat.Mqtt5ConnectionHandle

class FakeMqtt5ConnectionHandle : Mqtt5ConnectionHandle {
    val sentPackets = mutableListOf<ByteArray>()
    var closed: Boolean = false
    var closedWithDisconnect: Boolean? = null
    var allowSend: Boolean = true

    override suspend fun send(
        packetBytes: ByteArray,
    ): Boolean {
        if (closed || !allowSend) {
            return false
        }
        sentPackets.add(packetBytes)
        return true
    }

    override fun close(
        sendDisconnect: Boolean,
    ) {
        closed = true
        closedWithDisconnect = sendDisconnect
    }
}
