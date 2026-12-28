package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.config.NetworkPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectBudgetTrackerTest {
    @Test
    fun enforcesExponentialBackoffWithJitterAndCap() {
        val tracker = ReconnectBudgetTracker()
        val now = 1_000_000L

        val first = tracker.nextDelayForFailure(nowMillis = now, jitterFraction = 0.0)
        val second = tracker.nextDelayForFailure(nowMillis = now, jitterFraction = 0.0)
        val third = tracker.nextDelayForFailure(nowMillis = now, jitterFraction = 0.0)
        val fourth = tracker.nextDelayForFailure(nowMillis = now, jitterFraction = 1.0)

        assertEquals(NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS, first)
        assertEquals(NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS * 2, second)
        assertEquals(NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS * 4, third)
        assertEquals(
            (NetworkPolicy.TRACKING_RECONNECT_MAX_DELAY_MILLIS * 1.25).toLong(),
            fourth,
        )
    }

    @Test
    fun boundsReconnectScheduleToMinimumIntervalAndWellUnderTenHandshakesPerMinute() {
        val tracker = ReconnectBudgetTracker()
        var currentTimeMillis = 10_000_000L
        val handshakeTimestamps = mutableListOf<Long>()

        for (step in 0 until 20) {
            val wait = tracker.minimumWaitBeforeNextHandshake(currentTimeMillis)
            currentTimeMillis += wait
            tracker.recordHandshakeAttempt(currentTimeMillis)
            handshakeTimestamps.add(currentTimeMillis)
            tracker.recordConnected()
            val delayAfter429 = tracker.nextDelayForFailure(
                nowMillis = currentTimeMillis,
                jitterFraction = 0.0,
            )
            assertTrue(
                "Expected delay >= min interval (${NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS}ms), got $delayAfter429",
                delayAfter429 >= NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS,
            )
            currentTimeMillis += delayAfter429
        }

        for (i in 1 until handshakeTimestamps.size) {
            val gap = handshakeTimestamps[i] - handshakeTimestamps[i - 1]
            assertTrue(
                "Handshake gap $gap ms violated minimum interval",
                gap >= NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS,
            )
        }

        handshakeTimestamps.forEach { windowStart ->
            val windowEnd = windowStart + NetworkPolicy.TRACKING_HANDSHAKE_WINDOW_MILLIS
            val countInMinute = handshakeTimestamps.count { ts -> ts in windowStart until windowEnd }
            assertTrue(
                "Handshakes in rolling minute ($countInMinute) exceeded cap ${NetworkPolicy.TRACKING_MAX_HANDSHAKES_PER_MINUTE}",
                countInMinute <= NetworkPolicy.TRACKING_MAX_HANDSHAKES_PER_MINUTE,
            )
            assertTrue(
                "Handshakes in rolling minute ($countInMinute) must stay well under 10",
                countInMinute < 10,
            )
        }
    }
}
