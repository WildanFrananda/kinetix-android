package com.kinetix.shop.services.chat

interface Mqtt5Transport {
    fun connect(
        config: Mqtt5ConnectionConfig,
        listener: Mqtt5TransportListener,
    ): Mqtt5ConnectionHandle
}
