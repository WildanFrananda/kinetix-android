package com.kinetix.shop.services.chat

data class Mqtt5DisconnectPacket(
    val reasonCode: Int,
) : Mqtt5Packet
