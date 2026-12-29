package com.kinetix.shop.services.notification

import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeFcmTokenStore
import com.kinetix.shop.fakes.FakeNotificationApiService
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.PushTokenState
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class DefaultPushDeviceForgetterTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = NotificationErrorClassifier(errorParser)
    private val session = StoredSession(
        accessToken = "acc-1",
        refreshToken = "ref-1",
        expiresAtEpochSeconds = 4_000_000_000L,
        accountId = AccountId(12L),
        principalId = PrincipalId("buyer-1"),
        email = "buyer@kinetix.test",
        role = "customer",
    )

    @Test
    fun forgetBeforeSignOutSendsDeviceTokenBodyAndClearsRegisteredStateOn204() = runTest {
        val apiService = FakeNotificationApiService()
        val tokenStore = FakeFcmTokenStore(
            PushTokenState(
                currentToken = "tok-current",
                registeredToken = "tok-current",
                registeredPrincipalId = PrincipalId("buyer-1"),
                pendingForgetToken = "tok-previous",
                pendingForgetPrincipalId = PrincipalId("buyer-1"),
            )
        )
        val forgetter = DefaultPushDeviceForgetter(
            apiService = apiService,
            safeApiCaller = safeApiCaller,
            fcmTokenStore = tokenStore,
            errorClassifier = errorClassifier,
            crashReporter = FakeCrashReporter(),
        )

        forgetter.forgetBeforeSignOut(session)

        assertEquals(
            listOf("tok-previous", "tok-current"),
            apiService.forgetRequests.map { it.second.deviceToken },
        )
        assertNull(tokenStore.state.registeredToken)
        assertNull(tokenStore.state.registeredPrincipalId)
        assertNull(tokenStore.state.pendingForgetToken)
    }

    @Test
    fun forgetBeforeSignOutRecordsBreadcrumbAndKeepsPendingStateWhenServerRefuses() = runTest {
        val apiService = FakeNotificationApiService().apply {
            forgetHandler = { _, _ ->
                Response.error(
                    503,
                    """{"error":"STORE_UNAVAILABLE"}""".toResponseBody("application/json".toMediaType()),
                )
            }
        }
        val tokenStore = FakeFcmTokenStore(
            PushTokenState(
                currentToken = "tok-current",
                registeredToken = "tok-current",
                registeredPrincipalId = PrincipalId("buyer-1"),
            )
        )
        val crashReporter = FakeCrashReporter()
        val forgetter = DefaultPushDeviceForgetter(
            apiService = apiService,
            safeApiCaller = safeApiCaller,
            fcmTokenStore = tokenStore,
            errorClassifier = errorClassifier,
            crashReporter = crashReporter,
        )

        forgetter.forgetBeforeSignOut(session)

        assertEquals("tok-current", tokenStore.state.registeredToken)
        assertTrue(crashReporter.breadcrumbs.any { it.second == "forget_device_unconfirmed" })
    }
}
