package com.kinetix.shop.fakes

import com.kinetix.shop.services.chat.Mqtt5ConnectionConfig
import com.kinetix.shop.services.chat.Mqtt5ConnectionHandle
import com.kinetix.shop.services.chat.Mqtt5Transport
import com.kinetix.shop.services.chat.Mqtt5TransportListener

class FakeMqtt5Transport : Mqtt5Transport {
    val connections = mutableListOf<FakeMqtt5ConnectionRecord>()

    override fun connect(
        config: Mqtt5ConnectionConfig,
        listener: Mqtt5TransportListener,
    ): Mqtt5ConnectionHandle {
        val handle = FakeMqtt5ConnectionHandle()
        connections.add(
            FakeMqtt5ConnectionRecord(
                config = config,
                listener = listener,
                handle = handle,
            )
        )
        return handle
    }
}
