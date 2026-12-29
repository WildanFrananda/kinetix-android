package com.kinetix.shop.services.chat

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Mqtt5PacketCodec @Inject constructor() {
    fun encodeConnect(
        clientId: String,
        username: String,
        password: ByteArray,
        keepAliveSeconds: Int,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        writeUtf8String(body, PROTOCOL_NAME)
        body.write(PROTOCOL_LEVEL_V5)
        body.write(CONNECT_FLAGS_CLEAN_USER_PASS)
        writeUint16(body, keepAliveSeconds.coerceIn(0, 65535))
        writeVariableByteInt(body, 0)
        writeUtf8String(body, clientId)
        writeUtf8String(body, username)
        writeBinaryData(body, password)
        return framePacket(PACKET_TYPE_CONNECT shl 4, body.toByteArray())
    }

    fun encodeSubscribe(
        packetId: Int,
        topicFilters: List<String>,
        qos: Int = 1,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        writeUint16(body, packetId)
        writeVariableByteInt(body, 0)
        val options = qos.coerceIn(0, 2)
        topicFilters.forEach { filter ->
            writeUtf8String(body, filter)
            body.write(options)
        }
        return framePacket((PACKET_TYPE_SUBSCRIBE shl 4) or 0x02, body.toByteArray())
    }

    fun encodePublish(
        topic: String,
        payload: ByteArray,
        packetId: Int?,
        qos: Int = 1,
        dup: Boolean = false,
        correlationData: ByteArray? = null,
    ): ByteArray {
        val normalizedQos = qos.coerceIn(0, 2)
        val flags = (if (dup) 0x08 else 0x00) or (normalizedQos shl 1)
        val body = ByteArrayOutputStream()
        writeUtf8String(body, topic)
        if (normalizedQos > 0) {
            writeUint16(body, packetId ?: 1)
        }
        val properties = ByteArrayOutputStream()
        if (correlationData != null && correlationData.isNotEmpty()) {
            properties.write(PROP_CORRELATION_DATA)
            writeBinaryData(properties, correlationData)
        }
        val propertyBytes = properties.toByteArray()
        writeVariableByteInt(body, propertyBytes.size)
        body.write(propertyBytes)
        body.write(payload)
        return framePacket((PACKET_TYPE_PUBLISH shl 4) or flags, body.toByteArray())
    }

    fun encodePubAck(
        packetId: Int,
        reasonCode: Int = REASON_SUCCESS,
    ): ByteArray {
        val body = ByteArrayOutputStream()
        writeUint16(body, packetId)
        if (reasonCode != REASON_SUCCESS) {
            body.write(reasonCode and 0xFF)
            writeVariableByteInt(body, 0)
        }
        return framePacket(PACKET_TYPE_PUBACK shl 4, body.toByteArray())
    }

    fun encodePingReq(): ByteArray {
        return byteArrayOf((PACKET_TYPE_PINGREQ shl 4).toByte(), 0x00)
    }

    fun encodeDisconnect(
        reasonCode: Int = REASON_SUCCESS,
    ): ByteArray {
        if (reasonCode == REASON_SUCCESS) {
            return byteArrayOf((PACKET_TYPE_DISCONNECT shl 4).toByte(), 0x00)
        }
        val body = byteArrayOf((reasonCode and 0xFF).toByte(), 0x00)
        return framePacket(PACKET_TYPE_DISCONNECT shl 4, body)
    }

    fun readPacket(
        input: InputStream,
    ): Mqtt5Packet? {
        val firstByte = input.read()
        if (firstByte < 0) {
            return null
        }
        val packetType = (firstByte ushr 4) and 0x0F
        val flags = firstByte and 0x0F
        val remainingLength = readVariableByteInt(input)
        if (remainingLength !in 0..MAX_PACKET_BODY_BYTES) {
            throw IOException("MQTT packet exceeds maximum allowed size")
        }
        val body = readExactBytes(input, remainingLength)
        return decodePacketBody(
            packetType = packetType,
            flags = flags,
            body = body,
        )
    }

    private fun decodePacketBody(
        packetType: Int,
        flags: Int,
        body: ByteArray,
    ): Mqtt5Packet {
        val reader = ByteReader(body)
        return when (packetType) {
            PACKET_TYPE_CONNACK -> decodeConnAck(reader)
            PACKET_TYPE_PUBLISH -> decodePublish(flags, reader)
            PACKET_TYPE_PUBACK -> decodePubAck(reader)
            PACKET_TYPE_SUBACK -> decodeSubAck(reader)
            PACKET_TYPE_PINGRESP -> Mqtt5PingRespPacket
            PACKET_TYPE_DISCONNECT -> decodeDisconnect(reader)
            else -> throw IOException("Unsupported MQTT packet type $packetType")
        }
    }

    private fun decodeConnAck(
        reader: ByteReader,
    ): Mqtt5ConnAckPacket {
        val ackFlags = reader.readByte()
        val reasonCode = reader.readByte()
        var serverKeepAlive: Int? = null
        if (reader.hasRemaining()) {
            val propsLength = reader.readVariableByteInt()
            val propsEnd = reader.position + propsLength
            if (propsEnd > reader.limit) {
                throw IOException("Malformed CONNACK properties")
            }
            while (reader.position < propsEnd) {
                val propId = reader.readVariableByteInt()
                if (propId == PROP_SERVER_KEEP_ALIVE) {
                    serverKeepAlive = reader.readUint16()
                } else {
                    skipPropertyValue(propId, reader)
                }
            }
        }
        return Mqtt5ConnAckPacket(
            sessionPresent = (ackFlags and 0x01) != 0,
            reasonCode = reasonCode,
            serverKeepAliveSeconds = serverKeepAlive,
        )
    }

    private fun decodePublish(
        flags: Int,
        reader: ByteReader,
    ): Mqtt5PublishPacket {
        val dup = (flags and 0x08) != 0
        val qos = (flags ushr 1) and 0x03
        val retain = (flags and 0x01) != 0
        if (qos == 3) {
            throw IOException("Invalid MQTT PUBLISH QoS 3")
        }
        val topic = reader.readUtf8String()
        val packetId = if (qos > 0) reader.readUint16() else null
        val propsLength = reader.readVariableByteInt()
        val propsEnd = reader.position + propsLength
        if (propsEnd > reader.limit) {
            throw IOException("Malformed PUBLISH properties")
        }
        var correlationData: ByteArray? = null
        while (reader.position < propsEnd) {
            val propId = reader.readVariableByteInt()
            if (propId == PROP_CORRELATION_DATA) {
                correlationData = reader.readBinaryData()
            } else {
                skipPropertyValue(propId, reader)
            }
        }
        val payload = reader.readRemainingBytes()
        return Mqtt5PublishPacket(
            topic = topic,
            qos = qos,
            dup = dup,
            retain = retain,
            packetId = packetId,
            correlationData = correlationData,
            payload = payload,
        )
    }

    private fun decodePubAck(
        reader: ByteReader,
    ): Mqtt5PubAckPacket {
        val packetId = reader.readUint16()
        val reasonCode = if (reader.hasRemaining()) reader.readByte() else REASON_SUCCESS
        if (reader.hasRemaining()) {
            val propsLength = reader.readVariableByteInt()
            reader.skip(propsLength)
        }
        return Mqtt5PubAckPacket(
            packetId = packetId,
            reasonCode = reasonCode,
        )
    }

    private fun decodeSubAck(
        reader: ByteReader,
    ): Mqtt5SubAckPacket {
        val packetId = reader.readUint16()
        val propsLength = reader.readVariableByteInt()
        reader.skip(propsLength)
        val reasonCodes = mutableListOf<Int>()
        while (reader.hasRemaining()) {
            reasonCodes.add(reader.readByte())
        }
        return Mqtt5SubAckPacket(
            packetId = packetId,
            reasonCodes = reasonCodes,
        )
    }

    private fun decodeDisconnect(
        reader: ByteReader,
    ): Mqtt5DisconnectPacket {
        val reasonCode = if (reader.hasRemaining()) reader.readByte() else REASON_SUCCESS
        if (reader.hasRemaining()) {
            val propsLength = reader.readVariableByteInt()
            reader.skip(propsLength)
        }
        return Mqtt5DisconnectPacket(reasonCode = reasonCode)
    }

    private fun skipPropertyValue(
        propId: Int,
        reader: ByteReader,
    ) {
        when (propId) {
            0x01, 0x17, 0x19, 0x24, 0x25, 0x28, 0x29, 0x2A -> reader.skip(1)
            0x13, 0x21, 0x22, 0x23 -> reader.skip(2)
            0x02, 0x11, 0x18, 0x27 -> reader.skip(4)
            0x0B -> reader.readVariableByteInt()
            0x03, 0x08, 0x12, 0x15, 0x1A, 0x1C, 0x1F -> reader.readBinaryData()
            0x09, 0x16 -> reader.readBinaryData()
            0x26 -> {
                reader.readBinaryData()
                reader.readBinaryData()
            }
            else -> throw IOException("Unknown MQTT 5 property identifier $propId")
        }
    }

    private fun framePacket(
        headerByte: Int,
        body: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream(body.size + 5)
        out.write(headerByte and 0xFF)
        writeVariableByteInt(out, body.size)
        out.write(body)
        return out.toByteArray()
    }

    private fun writeUint16(
        out: ByteArrayOutputStream,
        value: Int,
    ) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeUtf8String(
        out: ByteArrayOutputStream,
        value: String,
    ) {
        writeBinaryData(out, value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeBinaryData(
        out: ByteArrayOutputStream,
        bytes: ByteArray,
    ) {
        writeUint16(out, bytes.size)
        out.write(bytes)
    }

    private fun writeVariableByteInt(
        out: ByteArrayOutputStream,
        rawValue: Int,
    ) {
        var remaining = rawValue
        do {
            var encodedByte = remaining % 128
            remaining /= 128
            if (remaining > 0) {
                encodedByte = encodedByte or 0x80
            }
            out.write(encodedByte)
        } while (remaining > 0)
    }

    private fun readVariableByteInt(
        input: InputStream,
    ): Int {
        var multiplier = 1
        var value = 0
        var count = 0
        while (count < 4) {
            val encodedByte = input.read()
            if (encodedByte < 0) {
                throw EOFException("Unexpected EOF while reading MQTT variable byte integer")
            }
            value += (encodedByte and 0x7F) * multiplier
            if ((encodedByte and 0x80) == 0) {
                return value
            }
            multiplier *= 128
            count += 1
        }
        throw IOException("Malformed MQTT variable byte integer")
    }

    private fun readExactBytes(
        input: InputStream,
        length: Int,
    ): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read < 0) {
                throw EOFException("Unexpected EOF while reading MQTT packet body")
            }
            offset += read
        }
        return buffer
    }

    private class ByteReader(
        private val bytes: ByteArray,
    ) {
        var position: Int = 0
            private set

        val limit: Int
            get() = bytes.size

        fun hasRemaining(): Boolean = position < limit

        fun readByte(): Int {
            if (position >= limit) {
                throw IOException("Truncated MQTT packet")
            }
            return bytes[position++].toInt() and 0xFF
        }

        fun readUint16(): Int {
            val high = readByte()
            val low = readByte()
            return (high shl 8) or low
        }

        fun readVariableByteInt(): Int {
            var multiplier = 1
            var value = 0
            var count = 0
            while (count < 4) {
                val encodedByte = readByte()
                value += (encodedByte and 0x7F) * multiplier
                if ((encodedByte and 0x80) == 0) {
                    return value
                }
                multiplier *= 128
                count += 1
            }
            throw IOException("Malformed MQTT variable byte integer in packet body")
        }

        fun readBinaryData(): ByteArray {
            val length = readUint16()
            if (position + length > limit) {
                throw IOException("Truncated MQTT binary data")
            }
            val copy = bytes.copyOfRange(position, position + length)
            position += length
            return copy
        }

        fun readUtf8String(): String {
            return String(readBinaryData(), StandardCharsets.UTF_8)
        }

        fun skip(
            count: Int,
        ) {
            if (count < 0 || position + count > limit) {
                throw IOException("Malformed MQTT skip length")
            }
            position += count
        }

        fun readRemainingBytes(): ByteArray {
            val copy = bytes.copyOfRange(position, limit)
            position = limit
            return copy
        }
    }

    companion object {
        const val REASON_SUCCESS = 0x00
        const val REASON_BAD_USERNAME_OR_PASSWORD = 0x86
        const val REASON_NOT_AUTHORIZED = 0x87
        const val REASON_SESSION_TAKEN_OVER = 0x8E
        const val REASON_ADMINISTRATIVE_ACTION = 0x98

        private const val PROTOCOL_NAME = "MQTT"
        private const val PROTOCOL_LEVEL_V5 = 5
        private const val CONNECT_FLAGS_CLEAN_USER_PASS = 0xC2
        private const val PACKET_TYPE_CONNECT = 1
        private const val PACKET_TYPE_CONNACK = 2
        private const val PACKET_TYPE_PUBLISH = 3
        private const val PACKET_TYPE_PUBACK = 4
        private const val PACKET_TYPE_SUBSCRIBE = 8
        private const val PACKET_TYPE_SUBACK = 9
        private const val PACKET_TYPE_PINGREQ = 12
        private const val PACKET_TYPE_PINGRESP = 13
        private const val PACKET_TYPE_DISCONNECT = 14
        private const val PROP_CORRELATION_DATA = 0x09
        private const val PROP_SERVER_KEEP_ALIVE = 0x13
        private const val MAX_PACKET_BODY_BYTES = 262_144
    }
}
