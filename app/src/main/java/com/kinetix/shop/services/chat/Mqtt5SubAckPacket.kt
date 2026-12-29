package com.kinetix.shop.services.chat

data class Mqtt5SubAckPacket(
    val packetId: Int,
    val reasonCodes: List<Int>,
) : Mqtt5Packet
