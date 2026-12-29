package com.kinetix.shop.fakes

import com.kinetix.shop.services.chat.Mqtt5ConnectionConfig
import com.kinetix.shop.services.chat.Mqtt5TransportListener

data class FakeMqtt5ConnectionRecord(
    val config: Mqtt5ConnectionConfig,
    val listener: Mqtt5TransportListener,
    val handle: FakeMqtt5ConnectionHandle,
)
