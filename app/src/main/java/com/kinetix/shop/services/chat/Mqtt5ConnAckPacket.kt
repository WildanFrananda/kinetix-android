package com.kinetix.shop.services.chat

data class Mqtt5ConnAckPacket(
    val sessionPresent: Boolean,
    val reasonCode: Int,
    val serverKeepAliveSeconds: Int?,
) : Mqtt5Packet
