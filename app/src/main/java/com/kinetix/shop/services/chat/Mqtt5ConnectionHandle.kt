package com.kinetix.shop.services.chat

interface Mqtt5ConnectionHandle {
    suspend fun send(
        packetBytes: ByteArray,
    ): Boolean

    fun close(
        sendDisconnect: Boolean = true,
    )
}
