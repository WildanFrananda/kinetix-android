package com.kinetix.shop.services.chat

data class Mqtt5PublishPacket(
    val topic: String,
    val qos: Int,
    val dup: Boolean,
    val retain: Boolean,
    val packetId: Int?,
    val correlationData: ByteArray?,
    val payload: ByteArray,
) : Mqtt5Packet {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Mqtt5PublishPacket) return false
        return topic == other.topic &&
            qos == other.qos &&
            dup == other.dup &&
            retain == other.retain &&
            packetId == other.packetId &&
            correlationData.contentEquals(other.correlationData) &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = topic.hashCode()
        result = 31 * result + qos
        result = 31 * result + dup.hashCode()
        result = 31 * result + retain.hashCode()
        result = 31 * result + (packetId ?: 0)
        result = 31 * result + (correlationData?.contentHashCode() ?: 0)
        result = 31 * result + payload.contentHashCode()
        return result
    }
}
