package com.kinetix.shop.services.chat

data class Mqtt5PubAckPacket(
    val packetId: Int,
    val reasonCode: Int,
) : Mqtt5Packet
