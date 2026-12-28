package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.config.AppConfig
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeJitterSource
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.fakes.FakeWebSocketTransport
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.tracking.TrackingConnectionStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultEdgeEventSocketClientTest {
    private val json = CoreModule.provideJson()
    private val frameParser = EventSocketFrameParser(json)
    private val jwtExpiryExtractor = JwtExpiryExtractor(json)

    private val orderIdA = OrderId("019a0000-0000-7000-8000-000000000101")
    private val orderNumberA = OrderNumber("ORD-2026-4812")
    private val orderIdB = OrderId("019a0000-0000-7000-8000-000000000202")
    private val orderNumberB = OrderNumber("ORD-2026-4899")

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
        clock: FakeClock,
        transport: FakeWebSocketTransport,
        sessionRepo: FakeSessionRepository,
        crashReporter: FakeCrashReporter = FakeCrashReporter(),
        requestIds: FakeRequestIdGenerator = FakeRequestIdGenerator(),
    ): DefaultEdgeEventSocketClient {
        return DefaultEdgeEventSocketClient(
            configCheckResult = AppConfigValid(
                AppConfig(
                    httpBase = "https://api.kinetix.invalid",
                    wsBase = "wss://api.kinetix.invalid",
                )
            ),
            transport = transport,
            frameParser = frameParser,
            jwtExpiryExtractor = jwtExpiryExtractor,
            sessionExecutionGateway = sessionRepo,
            requestIdGenerator = requestIds,
            jitterSource = FakeJitterSource(0.0),
            clock = clock,
            crashReporter = crashReporter,
            applicationScope = scope.backgroundScope,
        )
    }

    @Test
    fun closesRenewsAndReconnectsBeforeSubscribingAfterHandshakeTokenExpiry() = runTest(StandardTestDispatcher()) {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val initial = session(accessToken = "token-initial", expiresAtEpochSeconds = 1_700_000_100L)
        val renewed = session(accessToken = "token-renewed", expiresAtEpochSeconds = 1_700_001_000L)
        val sessionRepo = FakeSessionRepository(initial).apply {
            renewResult = Ok(renewed)
        }
        val transport = FakeWebSocketTransport(clock)
        val client = createClient(this, clock, transport, sessionRepo)

        val statesA = mutableListOf<TrackingStreamState>()
        val jobA = backgroundScope.launch {
            client.observeOrder(orderIdA, orderNumberA).collect { statesA.add(it) }
        }
        runCurrent()

        assertEquals(1, transport.connections.size)
        val firstConn = transport.connections[0]
        assertEquals("token-initial", firstConn.accessToken)
        firstConn.listener.onOpen(firstConn.handle)
        runCurrent()
        assertEquals(1, firstConn.handle.sentTexts.size)

        clock.currentEpochSeconds = 1_700_000_100L
        val statesB = mutableListOf<TrackingStreamState>()
        val jobB = backgroundScope.launch {
            client.observeOrder(orderIdB, orderNumberB).collect { statesB.add(it) }
        }
        runCurrent()

        assertEquals(1, firstConn.handle.sentTexts.size)
        assertTrue(firstConn.handle.closeCalls.any { it.second == "TOKEN_EXPIRED" })
        assertEquals(1, sessionRepo.renewCalls)
        assertEquals("token-initial", sessionRepo.lastRenewFailedToken)
        assertEquals(2, transport.connections.size)
        assertEquals("token-renewed", transport.connections[1].accessToken)

        val secondConn = transport.connections[1]
        secondConn.listener.onOpen(secondConn.handle)
        runCurrent()
        assertEquals(2, secondConn.handle.sentTexts.size)
        assertTrue(secondConn.handle.sentTexts.any { it.contains(orderIdA.value) })
        assertTrue(secondConn.handle.sentTexts.any { it.contains(orderIdB.value) })

        jobA.cancel()
        jobB.cancel()
        runCurrent()
    }

    @Test
    fun renewsOnceOn401SessionEndedAndStopsIfSecondAttemptAlsoReturns401() = runTest(StandardTestDispatcher()) {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val initial = session(accessToken = "token-stale", expiresAtEpochSeconds = 1_700_000_900L)
        val renewed = session(accessToken = "token-fresh", expiresAtEpochSeconds = 1_700_001_800L)
        val sessionRepo = FakeSessionRepository(initial).apply {
            renewResult = Ok(renewed)
        }
        val transport = FakeWebSocketTransport(clock)
        val client = createClient(this, clock, transport, sessionRepo)

        val states = mutableListOf<TrackingStreamState>()
        val job = backgroundScope.launch {
            client.observeOrder(orderIdA, orderNumberA).collect { states.add(it) }
        }
        runCurrent()

        assertEquals(1, transport.connections.size)
        transport.connections[0].listener.onFailure(
            WebSocketHandshakeFailure(
                httpStatus = 401,
                errorCode = "SESSION_ENDED",
                retryAfterSeconds = null,
                requestId = "req-1",
                isTransportError = false,
            )
        )
        runCurrent()

        assertEquals(1, sessionRepo.renewCalls)
        assertEquals(2, transport.connections.size)
        assertEquals("token-fresh", transport.connections[1].accessToken)

        transport.connections[1].listener.onFailure(
            WebSocketHandshakeFailure(
                httpStatus = 401,
                errorCode = "SESSION_ENDED",
                retryAfterSeconds = null,
                requestId = "req-2",
                isTransportError = false,
            )
        )
        runCurrent()

        assertEquals(1, sessionRepo.renewCalls)
        assertEquals(2, transport.connections.size)
        assertEquals(TrackingConnectionStatus.FAILED, states.last().connectionStatus)
        assertTrue(states.last().failure is UnauthorizedFailure)

        job.cancel()
        runCurrent()
    }

    @Test
    fun reportsSessionRequiredHandshakeRefusalToCrashReporterWithoutLooping() = runTest(StandardTestDispatcher()) {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val sessionRepo = FakeSessionRepository(session())
        val transport = FakeWebSocketTransport(clock)
        val crashReporter = FakeCrashReporter()
        val client = createClient(this, clock, transport, sessionRepo, crashReporter)

        val states = mutableListOf<TrackingStreamState>()
        val job = backgroundScope.launch {
            client.observeOrder(orderIdA, orderNumberA).collect { states.add(it) }
        }
        runCurrent()

        transport.connections[0].listener.onFailure(
            WebSocketHandshakeFailure(
                httpStatus = 401,
                errorCode = "SESSION_REQUIRED",
                retryAfterSeconds = null,
                requestId = "req-bug",
                isTransportError = false,
            )
        )
        runCurrent()

        assertEquals(1, crashReporter.nonFatalExceptions.size)
        assertEquals("SESSION_REQUIRED", crashReporter.customKeys["code"])
        assertEquals(TrackingConnectionStatus.FAILED, states.last().connectionStatus)
        advanceTimeBy(120_000L)
        runCurrent()
        assertEquals(1, transport.connections.size)

        job.cancel()
        runCurrent()
    }

    @Test
    fun bounds429HandshakeRetriesUnderTenPerMinuteWithMinimumInterval() = runTest(StandardTestDispatcher()) {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val sessionRepo = FakeSessionRepository(session())
        val transport = FakeWebSocketTransport(clock)
        val client = createClient(this, clock, transport, sessionRepo)

        val states = mutableListOf<TrackingStreamState>()
        val job = backgroundScope.launch {
            client.observeOrder(orderIdA, orderNumberA).collect { states.add(it) }
        }
        runCurrent()

        repeat(4) { attempt ->
            val conn = transport.connections[attempt]
            conn.listener.onFailure(
                WebSocketHandshakeFailure(
                    httpStatus = 429,
                    errorCode = "TOO_MANY_REQUESTS",
                    retryAfterSeconds = null,
                    requestId = "req-429-$attempt",
                    isTransportError = false,
                )
            )
            runCurrent()
            assertEquals(TrackingConnectionStatus.RECONNECTING, states.last().connectionStatus)
            assertTrue(states.last().failure is RateLimitedFailure)

            advanceTimeBy(NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS - 1L)
            runCurrent()
            assertEquals(attempt + 1, transport.connections.size)

            val remaining = when (attempt) {
                0 -> 1L
                1 -> NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS + 1L
                2 -> NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS * 3 + 1L
                else -> NetworkPolicy.TRACKING_RECONNECT_MAX_DELAY_MILLIS
            }
            clock.currentEpochSeconds += (NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS + remaining) / 1000L
            advanceTimeBy(remaining)
            runCurrent()
        }

        assertTrue(transport.connections.size < 10)
        job.cancel()
        runCurrent()
    }

    @Test
    fun resetsLivenessOnAnyInboundFrameIgnoresMissingPongWhileCommandAwaitsAckAndReconnectsWhenSilent() =
        runTest(StandardTestDispatcher()) {
            val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
            val sessionRepo = FakeSessionRepository(session())
            val transport = FakeWebSocketTransport(clock)
            val requestIds = FakeRequestIdGenerator().apply {
                queuedIds.addAll(listOf("req-connect-1", "req-sub-1", "req-ping-1", "req-ping-2", "req-connect-2"))
            }
            val client = createClient(this, clock, transport, sessionRepo, requestIds = requestIds)

            val job = backgroundScope.launch {
                client.observeOrder(orderIdA, orderNumberA).collect {}
            }
            runCurrent()

            val firstConn = transport.connections[0]
            firstConn.listener.onOpen(firstConn.handle)
            runCurrent()

            clock.currentEpochSeconds += 25L
            advanceTimeBy(NetworkPolicy.TRACKING_PING_INTERVAL_MILLIS)
            runCurrent()
            assertTrue(firstConn.handle.sentTexts.any { it.contains("system.ping") })

            clock.currentEpochSeconds += 10L
            advanceTimeBy(NetworkPolicy.TRACKING_PONG_TIMEOUT_MILLIS)
            runCurrent()
            assertEquals(0, firstConn.handle.cancelCalls)

            firstConn.listener.onMessage(
                """{"event":"command.ack","eventId":"e1","requestId":"req-sub-1","schemaVersion":1,"occurredAt":"2026-11-16T03:18:05Z","data":{"subscribed":true,"orderId":"${orderIdA.value}","orderNumber":"${orderNumberA.value}"}}"""
            )
            runCurrent()

            clock.currentEpochSeconds += 25L
            advanceTimeBy(NetworkPolicy.TRACKING_PING_INTERVAL_MILLIS)
            runCurrent()

            clock.currentEpochSeconds += 10L
            advanceTimeBy(NetworkPolicy.TRACKING_PONG_TIMEOUT_MILLIS)
            runCurrent()
            assertEquals(1, firstConn.handle.cancelCalls)

            job.cancel()
            runCurrent()
        }

    @Test
    fun deduplicatesEventIdAppliesLastWriteWinsByRecordedAtAndClosesOnSignOut() =
        runTest(StandardTestDispatcher()) {
            val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
            val sessionRepo = FakeSessionRepository(session())
            val transport = FakeWebSocketTransport(clock)
            val requestIds = FakeRequestIdGenerator().apply {
                queuedIds.addAll(listOf("req-conn-1", "req-sub-1"))
            }
            val client = createClient(this, clock, transport, sessionRepo, requestIds = requestIds)

            val states = mutableListOf<TrackingStreamState>()
            val job = backgroundScope.launch {
                client.observeOrder(orderIdA, orderNumberA).collect { states.add(it) }
            }
            runCurrent()

            val conn = transport.connections[0]
            conn.listener.onOpen(conn.handle)
            runCurrent()
            conn.listener.onMessage(
                """{"event":"command.ack","eventId":"e-ack","requestId":"req-sub-1","schemaVersion":1,"data":{"subscribed":true,"orderId":"${orderIdA.value}","orderNumber":"${orderNumberA.value}"}}"""
            )
            runCurrent()
            assertEquals(TrackingConnectionStatus.SUBSCRIBED_WAITING_POSITION, states.last().connectionStatus)

            conn.listener.onMessage(
                """{"event":"courier.location.updated","eventId":"evt-2","schemaVersion":1,"orderId":"${orderNumberA.value}","sequence":null,"occurredAt":"2026-11-16T03:20:05Z","data":{"driverId":17,"latitude":-6.1800,"longitude":106.8250,"bearingDeg":90.0,"speedKmh":24.0,"recordedAt":"2026-11-16T03:20:05Z"}}"""
            )
            runCurrent()
            assertEquals(TrackingConnectionStatus.TRACKING_LIVE, states.last().connectionStatus)
            assertEquals(-6.1800, requireNotNull(states.last().latestLocation).latitude, 0.0001)
            assertEquals(1, states.last().trailPoints.size)

            conn.listener.onMessage(
                """{"event":"courier.location.updated","eventId":"evt-2","schemaVersion":1,"orderId":"${orderNumberA.value}","sequence":null,"occurredAt":"2026-11-16T03:20:05Z","data":{"driverId":17,"latitude":-6.1900,"longitude":106.8299,"bearingDeg":90.0,"speedKmh":24.0,"recordedAt":"2026-11-16T03:20:06Z"}}"""
            )
            runCurrent()
            assertEquals(-6.1800, requireNotNull(states.last().latestLocation).latitude, 0.0001)

            conn.listener.onMessage(
                """{"event":"courier.location.updated","eventId":"evt-1-stale","schemaVersion":1,"orderId":"${orderNumberA.value}","sequence":null,"occurredAt":"2026-11-16T03:20:00Z","data":{"driverId":17,"latitude":-6.1700,"longitude":106.8200,"bearingDeg":45.0,"speedKmh":15.0,"recordedAt":"2026-11-16T03:20:00Z"}}"""
            )
            runCurrent()
            assertEquals(-6.1800, requireNotNull(states.last().latestLocation).latitude, 0.0001)

            conn.listener.onMessage(
                """{"event":"courier.location.updated","eventId":"evt-3-newer","schemaVersion":1,"orderId":"${orderNumberA.value}","sequence":null,"occurredAt":"2026-11-16T03:20:10Z","data":{"driverId":17,"latitude":-6.1820,"longitude":106.8260,"bearingDeg":95.0,"speedKmh":26.0,"recordedAt":"2026-11-16T03:20:10Z"}}"""
            )
            runCurrent()
            val latest = requireNotNull(states.last().latestLocation)
            assertNotNull(latest)
            assertEquals(-6.1820, latest.latitude, 0.0001)
            assertEquals(2, states.last().trailPoints.size)

            sessionRepo.signOut()
            runCurrent()
            assertTrue(conn.handle.closeCalls.any { it.second == "SIGNED_OUT" })
            assertEquals(TrackingConnectionStatus.DISCONNECTED, states.last().connectionStatus)

            job.cancel()
            runCurrent()
        }
}
