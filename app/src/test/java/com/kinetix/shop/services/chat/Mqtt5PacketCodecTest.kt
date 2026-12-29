package com.kinetix.shop.services.chat

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Mqtt5PacketCodecTest {
    private val codec = Mqtt5PacketCodec()

    @Test
    fun encodesConnectSubscribePublishWithCorrelationDataAndDecodesRoundTrip() {
        val connect = codec.encodeConnect(
            clientId = "kinetix-android-1",
            username = "usr-1",
            password = "jwt-token".toByteArray(StandardCharsets.UTF_8),
            keepAliveSeconds = 30,
        )
        assertEquals(0x10, connect[0].toInt() and 0xFF)
        assertEquals('M'.code, connect[4].toInt() and 0xFF)
        assertEquals('Q'.code, connect[5].toInt() and 0xFF)
        assertEquals('T'.code, connect[6].toInt() and 0xFF)
        assertEquals('T'.code, connect[7].toInt() and 0xFF)
        assertEquals(5, connect[8].toInt() and 0xFF)
        assertEquals(0xC2, connect[9].toInt() and 0xFF)

        val publishBytes = codec.encodePublish(
            topic = "kinetix/communication/principals/usr-1/outbox",
            payload = byteArrayOf(1, 2, 3, 4),
            packetId = 42,
            qos = 1,
            correlationData = "corr-42".toByteArray(StandardCharsets.UTF_8),
        )
        val decodedPublish = codec.readPacket(ByteArrayInputStream(publishBytes)) as Mqtt5PublishPacket
        assertEquals("kinetix/communication/principals/usr-1/outbox", decodedPublish.topic)
        assertEquals(1, decodedPublish.qos)
        assertEquals(42, decodedPublish.packetId)
        assertEquals("corr-42", String(decodedPublish.correlationData!!, StandardCharsets.UTF_8))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), decodedPublish.payload)

        val subscribeBytes = codec.encodeSubscribe(
            packetId = 7,
            topicFilters = listOf("a/b", "c/d"),
            qos = 1,
        )
        assertEquals(0x82, subscribeBytes[0].toInt() and 0xFF)

        val pubAckBytes = codec.encodePubAck(packetId = 42)
        val decodedPubAck = codec.readPacket(ByteArrayInputStream(pubAckBytes)) as Mqtt5PubAckPacket
        assertEquals(42, decodedPubAck.packetId)
        assertEquals(Mqtt5PacketCodec.REASON_SUCCESS, decodedPubAck.reasonCode)
    }

    @Test
    fun decodesConnAckWithExtraPropertiesSubAckPingRespAndDisconnect() {
        val connAckBody = ByteArrayOutputStream().apply {
            write(0x01)
            write(0x00)
            write(0x08)
            write(0x27)
            write(0x00); write(0x01); write(0x00); write(0x00)
            write(0x13)
            write(0x00); write(0x1E)
        }.toByteArray()
        val connAckRaw = byteArrayOf(0x20, connAckBody.size.toByte()) + connAckBody
        val connAck = codec.readPacket(ByteArrayInputStream(connAckRaw)) as Mqtt5ConnAckPacket
        assertTrue(connAck.sessionPresent)
        assertEquals(0x00, connAck.reasonCode)
        assertEquals(30, connAck.serverKeepAliveSeconds)

        val subAckRaw = byteArrayOf(
            0x90.toByte(),
            0x06,
            0x00, 0x09,
            0x00,
            0x01, 0x01, 0x01,
        )
        val subAck = codec.readPacket(ByteArrayInputStream(subAckRaw)) as Mqtt5SubAckPacket
        assertEquals(9, subAck.packetId)
        assertEquals(listOf(1, 1, 1), subAck.reasonCodes)

        val pingResp = codec.readPacket(ByteArrayInputStream(byteArrayOf(0xD0.toByte(), 0x00)))
        assertEquals(Mqtt5PingRespPacket, pingResp)

        val disconnect = codec.readPacket(
            ByteArrayInputStream(byteArrayOf(0xE0.toByte(), 0x02, 0x87.toByte(), 0x00)),
        ) as Mqtt5DisconnectPacket
        assertEquals(Mqtt5PacketCodec.REASON_NOT_AUTHORIZED, disconnect.reasonCode)

        assertNull(codec.readPacket(ByteArrayInputStream(ByteArray(0))))
    }
}
