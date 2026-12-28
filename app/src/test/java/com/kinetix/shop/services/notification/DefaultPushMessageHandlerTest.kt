package com.kinetix.shop.services.notification

import com.kinetix.shop.fakes.FakeAnalyticsTracker
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeFcmTokenStore
import com.kinetix.shop.models.ids.OrderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultPushMessageHandlerTest {
    @Test
    fun storesRefreshedTokenAndCapturesDeviceVerificationChallengeWithoutLoggingNonce() {
        val tokenStore = FakeFcmTokenStore()
        val crashReporter = FakeCrashReporter()
        val analyticsTracker = FakeAnalyticsTracker()
        val handler = DefaultPushMessageHandler(
            fcmTokenStore = tokenStore,
            crashReporter = crashReporter,
            analyticsTracker = analyticsTracker,
        )

        handler.onNewDeviceToken(" fcm-token-123 ")
        assertEquals("fcm-token-123", tokenStore.getToken())
        assertEquals("fcm_token_refreshed", analyticsTracker.events.single().first)

        handler.onDataMessageReceived(
            mapOf(
                "kind" to "DEVICE_VERIFICATION",
                "nonce" to "nonce-secret-99",
                "expires_at" to "2026-11-22T12:00:00Z",
            )
        )
        val challenge = handler.latestVerificationChallenge.value
        assertNotNull(challenge)
        assertEquals("nonce-secret-99", challenge?.nonce)
        assertEquals("2026-11-22T12:00:00Z", challenge?.expiresAt)
        assertFalse(crashReporter.breadcrumbs.any { it.second.contains("nonce-secret-99") })

        handler.clearVerificationChallenge()
        assertNull(handler.latestVerificationChallenge.value)
    }

    @Test
    fun validatesAndConsumesOrderDeepLinkUuid() {
        val handler = DefaultPushMessageHandler(
            fcmTokenStore = FakeFcmTokenStore(),
            crashReporter = FakeCrashReporter(),
            analyticsTracker = FakeAnalyticsTracker(),
        )

        handler.onNotificationOrderDeepLink("not-a-uuid")
        assertNull(handler.pendingDeepLinkOrderId.value)

        handler.onNotificationOrderDeepLink("  0B6D3C2E-8F1A-4C5D-9E2B-1A2B3C4D5E6F ")
        assertEquals(
            OrderId("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f"),
            handler.pendingDeepLinkOrderId.value,
        )

        handler.consumePendingDeepLinkOrderId()
        assertNull(handler.pendingDeepLinkOrderId.value)
    }
}
