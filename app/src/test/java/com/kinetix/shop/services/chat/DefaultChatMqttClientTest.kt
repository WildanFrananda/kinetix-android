package com.kinetix.shop.services.chat

import com.kinetix.shop.core.config.AppConfig
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeJitterSource
import com.kinetix.shop.fakes.FakeMqtt5Transport
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.call.VoiceCallEventKind
import com.kinetix.shop.models.call.VoiceCallRealtimeSignalEvent
import com.kinetix.shop.models.chat.ChatCommandStatus
import com.kinetix.shop.models.chat.ChatConnectionStatus
import com.kinetix.shop.models.chat.ChatRealtimeEvent
import com.kinetix.shop.models.chat.ChatRealtimeMessageEvent
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.CallId
import com.kinetix.shop.models.ids.ConversationId
import com.kinetix.shop.models.ids.MessageId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.services.call.CommunicationCallProtoCodec
import com.kinetix.shop.services.realtime.JwtExpiryExtractor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultChatMqttClientTest {
    private val json = CoreModule.provideJson()
    private val packetCodec = Mqtt5PacketCodec()
    private val callProtoCodec = CommunicationCallProtoCodec()
    private val protoCodec = CommunicationProtoCodec(callProtoCodec)
    private val inputValidator = ChatInputValidator()
    private val errorClassifier = CommunicationErrorClassifier(ApiErrorParser(json))
    private val jwtExpiryExtractor = JwtExpiryExtractor(json)

    private fun buildJwtWithExp(
        expSeconds: Long,
    ): String {
        val header = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"RS256"}""".toByteArray(StandardCharsets.UTF_8))
        val payload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"buyer-1","exp":$expSeconds}""".toByteArray(StandardCharsets.UTF_8))
        return "$header.$payload.sig"
    }

    private fun session(
        accessToken: String = "token-1",
        expiresAtEpochSeconds: Long = 1_700_000_900L,
    ): StoredSession {
        return StoredSession(
            accessToken = accessToken,
            refreshToken = "refresh-1",
            expiresAtEpochSeconds = expiresAtEpochSeconds,
            accountId = AccountId(12L),
            principalId = PrincipalId("buyer-1"),
            email = "buyer@kinetix.test",
            role = "customer",
        )
    }

    private fun createClient(
        scope: TestScope,
        transport: FakeMqtt5Transport,
        sessionRepository: FakeSessionRepository,
        clock: FakeClock = FakeClock(1_700_000_000L),
    ): DefaultChatMqttClient {
        return DefaultChatMqttClient(
            configCheckResult = AppConfigValid(
                AppConfig(
                    httpBase = "https://api.wildanfrananda.my.id",
                    wsBase = "wss://api.wildanfrananda.my.id",
                )
            ),
            transport = transport,
            packetCodec = packetCodec,
            protoCodec = protoCodec,
            callProtoCodec = callProtoCodec,
            inputValidator = inputValidator,
            errorClassifier = errorClassifier,
            jwtExpiryExtractor = jwtExpiryExtractor,
            sessionExecutionGateway = sessionRepository,
            requestIdGenerator = FakeRequestIdGenerator(),
            jitterSource = FakeJitterSource(),
            clock = clock,
            crashReporter = FakeCrashReporter(),
            applicationScope = scope.backgroundScope,
        )
    }

    @Test
    fun connectsSubscribesPublishesWithCorrelationDataAndAcksInboundMessages() = runTest {
        val transport = FakeMqtt5Transport()
        val sessionRepo = FakeSessionRepository(session())
        val client = createClient(this, transport, sessionRepo)

        val receivedEvents = mutableListOf<ChatRealtimeEvent>()
        val eventsJob = backgroundScope.launch {
            client.events.collect { receivedEvents.add(it) }
        }
        val acquireJob = backgroundScope.launch {
            client.acquireConnection().collect {}
        }
        runCurrent()

        assertEquals(1, transport.connections.size)
        val conn = transport.connections.first()
        assertEquals("api.wildanfrananda.my.id", conn.config.host)
        assertEquals(8883, conn.config.port)
        assertEquals("buyer-1", conn.config.username)
        assertEquals("token-1", String(conn.config.password, StandardCharsets.UTF_8))

        conn.listener.onPacketReceived(Mqtt5ConnAckPacket(false, 0x00, null))
        runCurrent()
        assertEquals(1, conn.handle.sentPackets.size)

        conn.listener.onPacketReceived(Mqtt5SubAckPacket(packetId = 1, reasonCodes = listOf(1, 1, 1, 1)))
        runCurrent()
        assertEquals(ChatConnectionStatus.LIVE, client.connectionStatus.value.connectionStatus)

        val sendDeferred = async {
            client.sendMessage(
                conversationId = ConversationId("conv-1"),
                body = "Halo penjual",
                clientMsgId = "cli-100",
            )
        }
        runCurrent()

        assertEquals(2, conn.handle.sentPackets.size)
        val sentPublish = packetCodec.readPacket(
            ByteArrayInputStream(conn.handle.sentPackets[1]),
        ) as Mqtt5PublishPacket
        assertEquals("kinetix/communication/principals/buyer-1/outbox", sentPublish.topic)
        assertEquals(1, sentPublish.qos)
        assertEquals("cli-100", String(sentPublish.correlationData!!, StandardCharsets.UTF_8))

        val replyPayload = buildSendAcceptedReplyBytes(
            correlationId = "cli-100",
            msgId = "msg-500",
            conversationId = "conv-1",
            sender = "buyer-1",
            body = "Halo penjual",
            clientMsgId = "cli-100",
        )
        conn.listener.onPacketReceived(
            Mqtt5PublishPacket(
                topic = "kinetix/communication/principals/buyer-1/replies",
                qos = 1,
                dup = false,
                retain = false,
                packetId = 77,
                correlationData = "cli-100".toByteArray(StandardCharsets.UTF_8),
                payload = replyPayload,
            )
        )
        runCurrent()

        val sendResult = sendDeferred.await() as Ok
        assertEquals(ChatCommandStatus.ACCEPTED, sendResult.value.status)
        assertEquals(MessageId("msg-500"), sendResult.value.message?.id)

        val pubAck = packetCodec.readPacket(
            ByteArrayInputStream(conn.handle.sentPackets.last()),
        ) as Mqtt5PubAckPacket
        assertEquals(77, pubAck.packetId)

        val inboundMsgPayload = buildChatMessageBytes(
            msgId = "msg-501",
            conversationId = "conv-1",
            sender = "merchant-1",
            body = "Siap diproses",
            clientMsgId = "m-1",
        )
        conn.listener.onPacketReceived(
            Mqtt5PublishPacket(
                topic = "kinetix/communication/principals/buyer-1/messages",
                qos = 1,
                dup = false,
                retain = false,
                packetId = 78,
                correlationData = null,
                payload = inboundMsgPayload,
            )
        )
        runCurrent()

        assertTrue(receivedEvents.any { it is ChatRealtimeMessageEvent && it.message.id == MessageId("msg-501") })

        val callPayload = callProtoCodec.encodeCancelCallCommand("call-req-1", CallId("call-42"))
        val callDeferred = async {
            client.sendCallCommand(callPayload, "call-req-1")
        }
        runCurrent()

        val callReplyBytes = buildCallAcceptedReplyBytes(
            correlationId = "call-req-1",
            callId = "call-42",
        )
        conn.listener.onPacketReceived(
            Mqtt5PublishPacket(
                topic = "kinetix/communication/principals/buyer-1/replies",
                qos = 1,
                dup = false,
                retain = false,
                packetId = 79,
                correlationData = "call-req-1".toByteArray(StandardCharsets.UTF_8),
                payload = callReplyBytes,
            )
        )
        runCurrent()

        val callReplyResult = callDeferred.await() as Ok
        assertEquals(CallId("call-42"), callReplyResult.value.call?.id)

        val incomingCallEventBytes = buildIncomingCallEventBytes("call-99")
        conn.listener.onPacketReceived(
            Mqtt5PublishPacket(
                topic = "kinetix/communication/principals/buyer-1/calls",
                qos = 1,
                dup = false,
                retain = false,
                packetId = 80,
                correlationData = null,
                payload = incomingCallEventBytes,
            )
        )
        runCurrent()

        assertTrue(
            receivedEvents.any {
                it is VoiceCallRealtimeSignalEvent &&
                    it.signal.kind == VoiceCallEventKind.INCOMING &&
                    it.signal.call.id == CallId("call-99")
            }
        )

        acquireJob.cancel()
        eventsJob.cancel()
        runCurrent()
        assertTrue(conn.handle.closed)
        assertEquals(ChatConnectionStatus.DISCONNECTED, client.connectionStatus.value.connectionStatus)
    }

    @Test
    fun renewsSessionOnceOnAuthRefusedConnAckAndMapsRefusedCommandReply() = runTest(StandardTestDispatcher()) {
        val transport = FakeMqtt5Transport()
        val sessionRepo = FakeSessionRepository(session(accessToken = "stale-token"))
        sessionRepo.renewResult = Ok(session(accessToken = "fresh-token"))
        val client = createClient(this, transport, sessionRepo)

        val acquireJob = backgroundScope.launch {
            client.acquireConnection().collect {}
        }
        runCurrent()

        assertEquals(1, transport.connections.size)
        transport.connections[0].listener.onPacketReceived(
            Mqtt5ConnAckPacket(
                sessionPresent = false,
                reasonCode = Mqtt5PacketCodec.REASON_BAD_USERNAME_OR_PASSWORD,
                serverKeepAliveSeconds = null,
            )
        )
        runCurrent()

        assertEquals(1, sessionRepo.renewCalls)
        assertEquals(2, transport.connections.size)
        assertEquals("fresh-token", String(transport.connections[1].config.password, StandardCharsets.UTF_8))

        transport.connections[1].listener.onPacketReceived(Mqtt5ConnAckPacket(false, 0x00, null))
        runCurrent()
        transport.connections[1].listener.onPacketReceived(Mqtt5SubAckPacket(1, listOf(1, 1, 1, 1)))
        runCurrent()

        val refusedDeferred = async {
            client.sendMessage(
                conversationId = ConversationId("missing-conv"),
                body = "Ping",
                clientMsgId = "cli-refused",
            )
        }
        runCurrent()

        val refusedPayload = buildSendRefusedReplyBytes(
            correlationId = "cli-refused",
            errorCode = "conversation_not_found",
        )
        transport.connections[1].listener.onPacketReceived(
            Mqtt5PublishPacket(
                topic = "kinetix/communication/principals/buyer-1/replies",
                qos = 1,
                dup = false,
                retain = false,
                packetId = 90,
                correlationData = "cli-refused".toByteArray(StandardCharsets.UTF_8),
                payload = refusedPayload,
            )
        )
        runCurrent()

        val result = refusedDeferred.await() as Err
        assertEquals(NotFoundFailure("CHAT_CONVERSATION_NOT_FOUND"), result.failure)

        acquireJob.cancel()
        runCurrent()
    }

    @Test
    fun proactivelyRenewsBeforeJwtExpiryAndClosesOnSignOut() = runTest {
        val clock = FakeClock(1_700_000_000L)
        val expiringToken = buildJwtWithExp(1_700_000_070L)
        val renewedToken = buildJwtWithExp(1_700_000_900L)
        val transport = FakeMqtt5Transport()
        val sessionRepo = FakeSessionRepository(
            session(accessToken = expiringToken, expiresAtEpochSeconds = 1_700_000_070L)
        )
        sessionRepo.renewResult = Ok(
            session(accessToken = renewedToken, expiresAtEpochSeconds = 1_700_000_900L)
        )
        val client = createClient(this, transport, sessionRepo, clock)

        val acquireJob = backgroundScope.launch {
            client.acquireConnection().collect {}
        }
        runCurrent()

        assertEquals(1, transport.connections.size)
        transport.connections[0].listener.onPacketReceived(Mqtt5ConnAckPacket(false, 0x00, null))
        runCurrent()
        transport.connections[0].listener.onPacketReceived(Mqtt5SubAckPacket(1, listOf(1, 1, 1, 1)))
        runCurrent()

        clock.currentEpochSeconds = 1_700_000_011L
        advanceTimeBy(11_000L)
        runCurrent()

        assertEquals(1, sessionRepo.renewCalls)
        assertEquals(2, transport.connections.size)
        assertEquals(renewedToken, String(transport.connections[1].config.password, StandardCharsets.UTF_8))

        sessionRepo.updateSession(null)
        runCurrent()
        assertTrue(transport.connections[1].handle.closed)
        assertEquals(ChatConnectionStatus.DISCONNECTED, client.connectionStatus.value.connectionStatus)

        acquireJob.cancel()
        runCurrent()
    }

    private fun buildChatMessageBytes(
        msgId: String,
        conversationId: String,
        sender: String,
        body: String,
        clientMsgId: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, msgId)
        writeStringField(out, 2, conversationId)
        writeStringField(out, 3, sender)
        writeStringField(out, 4, body)
        writeVarintField(out, 5, 1_797_936_005_000L)
        writeStringField(out, 6, clientMsgId)
        return out.toByteArray()
    }

    private fun buildSendAcceptedReplyBytes(
        correlationId: String,
        msgId: String,
        conversationId: String,
        sender: String,
        body: String,
        clientMsgId: String,
    ): ByteArray {
        val msgBytes = buildChatMessageBytes(msgId, conversationId, sender, body, clientMsgId)
        val sub = ByteArrayOutputStream()
        writeVarintField(sub, 1, 1L)
        writeBytesField(sub, 2, msgBytes)
        writeVarintField(sub, 5, 1L)
        val envelope = ByteArrayOutputStream()
        writeStringField(envelope, 1, correlationId)
        writeBytesField(envelope, 2, sub.toByteArray())
        return envelope.toByteArray()
    }

    private fun buildSendRefusedReplyBytes(
        correlationId: String,
        errorCode: String,
    ): ByteArray {
        val sub = ByteArrayOutputStream()
        writeVarintField(sub, 1, 2L)
        writeStringField(sub, 3, errorCode)
        val envelope = ByteArrayOutputStream()
        writeStringField(envelope, 1, correlationId)
        writeBytesField(envelope, 2, sub.toByteArray())
        return envelope.toByteArray()
    }

    private fun buildCallRecordBytes(
        callId: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeStringField(out, 1, callId)
        writeStringField(out, 2, "conv-1")
        writeStringField(out, 3, "ORD-2026-0419")
        writeStringField(out, 4, "merchant-1")
        writeStringField(out, 5, "buyer-1")
        writeVarintField(out, 6, 2L)
        writeVarintField(out, 8, 1_797_936_000_000L)
        return out.toByteArray()
    }

    private fun buildCallAcceptedReplyBytes(
        correlationId: String,
        callId: String,
    ): ByteArray {
        val sub = ByteArrayOutputStream()
        writeVarintField(sub, 1, 1L)
        writeBytesField(sub, 2, buildCallRecordBytes(callId))
        val envelope = ByteArrayOutputStream()
        writeStringField(envelope, 1, correlationId)
        writeBytesField(envelope, 4, sub.toByteArray())
        return envelope.toByteArray()
    }

    private fun buildIncomingCallEventBytes(
        callId: String,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarintField(out, 1, 1L)
        writeBytesField(out, 2, buildCallRecordBytes(callId))
        writeVarintField(out, 7, 1_797_936_040_000L)
        return out.toByteArray()
    }

    private fun writeStringField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: String,
    ) {
        writeBytesField(out, fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
    }

    private fun writeBytesField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        bytes: ByteArray,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or 2L)
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun writeVarintField(
        out: ByteArrayOutputStream,
        fieldNumber: Int,
        value: Long,
    ) {
        writeVarint(out, (fieldNumber.toLong() shl 3) or 0L)
        writeVarint(out, value)
    }

    private fun writeVarint(
        out: ByteArrayOutputStream,
        rawValue: Long,
    ) {
        var remaining = rawValue
        while ((remaining and 0x7FL.inv()) != 0L) {
            out.write(((remaining and 0x7FL) or 0x80L).toInt())
            remaining = remaining ushr 7
        }
        out.write((remaining and 0x7FL).toInt())
    }
}
