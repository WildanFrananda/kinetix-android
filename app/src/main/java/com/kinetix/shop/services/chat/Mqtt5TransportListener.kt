package com.kinetix.shop.services.chat

interface Mqtt5TransportListener {
    fun onPacketReceived(
        packet: Mqtt5Packet,
    )

    fun onClosed(
        isTimeout: Boolean,
        isError: Boolean,
    )
}
