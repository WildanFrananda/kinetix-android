package com.kinetix.shop.services.realtime

import com.kinetix.shop.core.config.NetworkPolicy

class ReconnectBudgetTracker(
    private val minIntervalMillis: Long = NetworkPolicy.TRACKING_RECONNECT_MIN_INTERVAL_MILLIS,
    private val initialDelayMillis: Long = NetworkPolicy.TRACKING_RECONNECT_INITIAL_DELAY_MILLIS,
    private val maxDelayMillis: Long = NetworkPolicy.TRACKING_RECONNECT_MAX_DELAY_MILLIS,
    private val windowMillis: Long = NetworkPolicy.TRACKING_HANDSHAKE_WINDOW_MILLIS,
    private val maxHandshakesPerWindow: Int = NetworkPolicy.TRACKING_MAX_HANDSHAKES_PER_MINUTE,
) {
    private val attemptTimestampsMillis = ArrayDeque<Long>()
    private var consecutiveFailures: Int = 0

    fun recordHandshakeAttempt(
        nowMillis: Long,
    ) {
        pruneOldAttempts(nowMillis)
        attemptTimestampsMillis.addLast(nowMillis)
    }

    fun recordConnected() {
        consecutiveFailures = 0
    }

    fun recentAttemptCount(
        nowMillis: Long,
    ): Int {
        pruneOldAttempts(nowMillis)
        return attemptTimestampsMillis.size
    }

    fun nextDelayForFailure(
        nowMillis: Long,
        jitterFraction: Double,
        minServerDelayMillis: Long = 0L,
    ): Long {
        val currentAttempt = consecutiveFailures
        consecutiveFailures += 1
        return computeDelayMillis(
            attemptIndex = currentAttempt,
            nowMillis = nowMillis,
            jitterFraction = jitterFraction,
            minServerDelayMillis = minServerDelayMillis,
        )
    }

    fun minimumWaitBeforeNextHandshake(
        nowMillis: Long,
    ): Long {
        pruneOldAttempts(nowMillis)
        val lastAttempt = attemptTimestampsMillis.lastOrNull()
        val intervalWait = if (lastAttempt != null) {
            ((lastAttempt + minIntervalMillis) - nowMillis).coerceAtLeast(0L)
        } else {
            0L
        }

        val windowWait = if (attemptTimestampsMillis.size >= maxHandshakesPerWindow) {
            val oldest = attemptTimestampsMillis.first()
            ((oldest + windowMillis) - nowMillis).coerceAtLeast(0L)
        } else {
            0L
        }

        return maxOf(intervalWait, windowWait)
    }

    private fun computeDelayMillis(
        attemptIndex: Int,
        nowMillis: Long,
        jitterFraction: Double,
        minServerDelayMillis: Long,
    ): Long {
        val clampedShift = attemptIndex.coerceIn(0, MAX_BACKOFF_SHIFT)
        val scaledBase = initialDelayMillis * (1L shl clampedShift)
        val cappedBase = scaledBase.coerceAtMost(maxDelayMillis)
        val clampedJitter = jitterFraction.coerceIn(0.0, 1.0)
        val jitterOffset = (cappedBase * JITTER_RATIO * clampedJitter).toLong()
        val backoffWithJitter = cappedBase + jitterOffset
        val budgetWait = minimumWaitBeforeNextHandshake(nowMillis)
        return maxOf(
            backoffWithJitter,
            budgetWait,
            minServerDelayMillis.coerceAtLeast(0L),
        )
    }

    private fun pruneOldAttempts(
        nowMillis: Long,
    ) {
        val cutoff = nowMillis - windowMillis
        while (attemptTimestampsMillis.isNotEmpty() && attemptTimestampsMillis.first() <= cutoff) {
            attemptTimestampsMillis.removeFirst()
        }
    }

    companion object {
        private const val MAX_BACKOFF_SHIFT = 4
        private const val JITTER_RATIO = 0.25
    }
}
