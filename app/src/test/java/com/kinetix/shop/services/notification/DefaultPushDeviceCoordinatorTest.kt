package com.kinetix.shop.services.notification

import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.notification.RegisterDeviceResponseDto
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeDeviceVerificationScheduler
import com.kinetix.shop.fakes.FakeFcmTokenProvider
import com.kinetix.shop.fakes.FakeFcmTokenStore
import com.kinetix.shop.fakes.FakeNotificationApiService
import com.kinetix.shop.fakes.FakePushDeviceForgetter
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.PushRegistrationStatus
import com.kinetix.shop.models.notification.PushTokenState
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class DefaultPushDeviceCoordinatorTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = NotificationErrorClassifier(errorParser)
    private val buyerSession = StoredSession(
        accessToken = "acc-buyer-1",
        refreshToken = "ref-buyer-1",
        expiresAtEpochSeconds = 4_000_000_000L,
        accountId = AccountId(12L),
        principalId = PrincipalId("0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f"),
        email = "buyer@kinetix.test",
        role = "customer",
    )

    private fun createCoordinator(
        apiService: FakeNotificationApiService = FakeNotificationApiService(),
        sessionRepository: FakeSessionRepository = FakeSessionRepository(buyerSession),
        tokenStore: FakeFcmTokenStore = FakeFcmTokenStore(),
        tokenProvider: FakeFcmTokenProvider = FakeFcmTokenProvider(),
        forgetter: FakePushDeviceForgetter = FakePushDeviceForgetter(),
        scheduler: FakeDeviceVerificationScheduler = FakeDeviceVerificationScheduler(),
        clock: FakeClock = FakeClock(currentEpochSeconds = 1_792_639_200L),
        crashReporter: FakeCrashReporter = FakeCrashReporter(),
    ): DefaultPushDeviceCoordinator {
        return DefaultPushDeviceCoordinator(
            apiService = apiService,
            safeApiCaller = safeApiCaller,
            sessionExecutionGateway = sessionRepository,
            fcmTokenStore = tokenStore,
            fcmTokenProvider = tokenProvider,
            pushDeviceForgetter = forgetter,
            verificationScheduler = scheduler,
            errorClassifier = errorClassifier,
            clock = clock,
            crashReporter = crashReporter,
        )
    }

    @Test
    fun registersOncePerRunForSameTokenAndPrincipalPairAndReRegistersWhenForced() = runTest {
        val apiService = FakeNotificationApiService()
        val tokenStore = FakeFcmTokenStore()
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenStore = tokenStore,
        )

        val first = coordinator.registerDeviceIfNeeded(force = false)
        assertTrue(first is Ok)
        assertEquals(PushRegistrationStatus.REGISTERED, (first as Ok).value.status)
        assertEquals(1, apiService.registerRequests.size)
        assertEquals("ANDROID", apiService.registerRequests.single().second.platform)
        assertEquals(buyerSession.principalId, tokenStore.state.registeredPrincipalId)

        val second = coordinator.registerDeviceIfNeeded(force = false)
        assertTrue(second is Ok)
        assertEquals(1, apiService.registerRequests.size)

        val forced = coordinator.registerDeviceIfNeeded(force = true)
        assertTrue(forced is Ok)
        assertEquals(2, apiService.registerRequests.size)
    }

    @Test
    fun completesDeviceOwnershipChallengeFrom202AndNeverResendsRejectedNonce() = runTest {
        val apiService = FakeNotificationApiService().apply {
            registerHandler = { _, _ ->
                Response.success(
                    202,
                    RegisterDeviceResponseDto(
                        registered = false,
                        state = "DEVICE_VERIFICATION_PENDING",
                        expiresAt = "2026-10-22T03:25:00.481236Z",
                    ),
                )
            }
            verifyHandler = { _, request ->
                if (request.nonce == "bad-nonce") {
                    errorJson(
                        422,
                        """{"error":"VERIFICATION_FAILED","message":"the nonce does not match; 4 attempt(s) left"}""",
                    )
                } else {
                    Response.success(RegisterDeviceResponseDto(registered = true, alreadyRegistered = false))
                }
            }
        }
        val tokenStore = FakeFcmTokenStore()
        val clock = FakeClock(currentEpochSeconds = 1_792_639_200L)
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenStore = tokenStore,
            clock = clock,
        )

        val pending = coordinator.registerDeviceIfNeeded()
        assertTrue(pending is Ok)
        assertEquals(PushRegistrationStatus.VERIFICATION_PENDING, (pending as Ok).value.status)

        val failedAttempt = coordinator.handleVerificationChallenge(
            nonce = "bad-nonce",
            expiresAtIso = "2026-10-22T03:25:00.481236Z",
        )
        assertTrue(failedAttempt is Err)
        assertEquals(ValidationFailure("VERIFICATION_FAILED"), (failedAttempt as Err).failure)
        assertEquals(1, apiService.verifyRequests.size)

        val duplicateBadAttempt = coordinator.handleVerificationChallenge(
            nonce = "bad-nonce",
            expiresAtIso = "2026-10-22T03:25:00.481236Z",
        )
        assertTrue(duplicateBadAttempt is Ok)
        assertEquals(1, apiService.verifyRequests.size)

        val verified = coordinator.handleVerificationChallenge(
            nonce = "Vq3tX8mK2pL7wR9cN4bY6hJ1sD5fG0aZ-eU_iO3kQ7w",
            expiresAtIso = "2026-10-22T03:25:00.481236Z",
        )
        assertTrue(verified is Ok)
        assertEquals(PushRegistrationStatus.REGISTERED, (verified as Ok).value.status)
        assertEquals(2, apiService.verifyRequests.size)
        assertNull(tokenStore.state.pendingVerificationToken)
    }

    @Test
    fun handlesAddressGoneByRefreshingFcmTokenAndRetryingOnce() = runTest {
        val apiService = FakeNotificationApiService().apply {
            registerHandler = { _, request ->
                if (request.deviceToken == "stale-fcm-token") {
                    errorJson(
                        422,
                        """{"error":"ADDRESS_GONE","message":"the push provider says this device token no longer exists"}""",
                    )
                } else {
                    Response.success(RegisterDeviceResponseDto(registered = true, alreadyRegistered = false))
                }
            }
        }
        val tokenProvider = FakeFcmTokenProvider(
            currentToken = "stale-fcm-token",
            refreshedToken = "fresh-fcm-token",
        )
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenProvider = tokenProvider,
        )

        val outcome = coordinator.registerDeviceIfNeeded()

        assertTrue(outcome is Ok)
        assertEquals(PushRegistrationStatus.REGISTERED, (outcome as Ok).value.status)
        assertEquals(1, tokenProvider.refreshCalls)
        assertEquals(
            listOf("stale-fcm-token", "fresh-fcm-token"),
            apiService.registerRequests.map { it.second.deviceToken },
        )
    }

    @Test
    fun handles429AlreadyPendingLimitReached502RejectedAnd503Unavailable() = runTest {
        val clock = FakeClock(currentEpochSeconds = 1_792_639_200L)
        val tokenStore = FakeFcmTokenStore()
        var mode = "already_pending"
        val apiService = FakeNotificationApiService().apply {
            registerHandler = { _, _ ->
                when (mode) {
                    "already_pending" -> errorResponseWithHeader(
                        status = 429,
                        headerName = "Retry-After",
                        headerValue = "413",
                        body = """{"error":"VERIFICATION_ALREADY_PENDING","message":"proof already sent"}""",
                    )
                    "limit_reached" -> errorResponseWithHeader(
                        status = 429,
                        headerName = "Retry-After",
                        headerValue = "1878",
                        body = """{"error":"VERIFICATION_LIMIT_REACHED","message":"limit reached"}""",
                    )
                    "sender_rejected" -> errorJson(
                        502,
                        """{"error":"SENDER_REJECTED","message":"refused"}""",
                    )
                    else -> errorResponseWithHeader(
                        status = 503,
                        headerName = "Retry-After",
                        headerValue = "30",
                        body = """{"error":"SENDER_UNAVAILABLE","message":"throttled"}""",
                    )
                }
            }
        }
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenStore = tokenStore,
            clock = clock,
        )

        val alreadyPending = coordinator.registerDeviceIfNeeded()
        assertTrue(alreadyPending is Err)
        assertEquals(
            RateLimitedFailure(retryAfterSeconds = 413, code = "VERIFICATION_ALREADY_PENDING"),
            (alreadyPending as Err).failure,
        )
        assertEquals(PushRegistrationStatus.VERIFICATION_PENDING, coordinator.registrationSnapshot.value.status)

        mode = "limit_reached"
        val limitReached = coordinator.registerDeviceIfNeeded(force = true)
        assertTrue(limitReached is Err)
        assertEquals(
            RateLimitedFailure(retryAfterSeconds = 1878, code = "VERIFICATION_LIMIT_REACHED"),
            (limitReached as Err).failure,
        )
        assertEquals(PushRegistrationStatus.RATE_LIMITED, coordinator.registrationSnapshot.value.status)

        mode = "sender_rejected"
        val rejected = coordinator.registerDeviceIfNeeded(force = true)
        assertTrue(rejected is Err)
        assertEquals(ConflictFailure("SENDER_REJECTED"), (rejected as Err).failure)
        assertEquals(PushRegistrationStatus.REJECTED, coordinator.registrationSnapshot.value.status)

        mode = "sender_unavailable"
        val unavailable = coordinator.registerDeviceIfNeeded(force = true)
        assertTrue(unavailable is Err)
        assertEquals(UnavailableFailure("SENDER_UNAVAILABLE", 30), (unavailable as Err).failure)
        assertEquals(PushRegistrationStatus.UNAVAILABLE, coordinator.registrationSnapshot.value.status)
    }

    @Test
    fun schedulesExpeditedWorkerOnTransientChallengeErrorAndReRegistersOnNotPending() = runTest {
        var failVerify = true
        val apiService = FakeNotificationApiService().apply {
            verifyHandler = { _, _ ->
                if (failVerify) {
                    throw IOException("offline")
                }
                errorJson(
                    422,
                    """{"error":"VERIFICATION_NOT_PENDING","message":"no proof pending"}""",
                )
            }
            registerHandler = { _, _ ->
                Response.success(RegisterDeviceResponseDto(registered = true, alreadyRegistered = false))
            }
        }
        val scheduler = FakeDeviceVerificationScheduler()
        val tokenStore = FakeFcmTokenStore(
            PushTokenState(
                currentToken = "tok-1",
                pendingVerificationToken = "tok-1",
                pendingVerificationPrincipalId = buyerSession.principalId,
                pendingVerificationExpiresAtIso = "2026-10-22T03:25:00Z",
            )
        )
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenStore = tokenStore,
            scheduler = scheduler,
            clock = FakeClock(currentEpochSeconds = 1_792_639_200L),
        )

        val transient = coordinator.handleVerificationChallenge(
            nonce = "nonce-123",
            expiresAtIso = "2026-10-22T03:25:00Z",
        )
        assertTrue(transient is Err)
        assertEquals(1, scheduler.scheduleCalls)

        failVerify = false
        val workerOutcome = coordinator.flushPendingVerificationChallenge()
        assertEquals(OutboxFlushOutcome.COMPLETED, workerOutcome)
        assertEquals(1, apiService.registerRequests.size)
        assertEquals(PushRegistrationStatus.REGISTERED, coordinator.registrationSnapshot.value.status)
    }

    @Test
    fun tokenRotationRegistersNewTokenAndForgetsPreviousTokenAndReportsNotConfiguredWhenFirebaseAbsent() = runTest {
        val tokenStore = FakeFcmTokenStore(
            PushTokenState(
                currentToken = "old-token",
                registeredToken = "old-token",
                registeredPrincipalId = buyerSession.principalId,
            )
        )
        val forgetter = FakePushDeviceForgetter()
        val apiService = FakeNotificationApiService()
        val tokenProvider = FakeFcmTokenProvider(currentToken = "new-rotated-token")
        val coordinator = createCoordinator(
            apiService = apiService,
            tokenStore = tokenStore,
            tokenProvider = tokenProvider,
            forgetter = forgetter,
        )

        val rotated = coordinator.onTokenRotated("new-rotated-token")
        assertTrue(rotated is Ok)
        assertEquals(listOf("old-token"), forgetter.staleTokenRequests.map { it.second })
        assertEquals(listOf("new-rotated-token"), apiService.registerRequests.map { it.second.deviceToken })

        val unconfiguredApi = FakeNotificationApiService()
        val unconfiguredCoordinator = createCoordinator(
            apiService = unconfiguredApi,
            tokenStore = FakeFcmTokenStore(),
            tokenProvider = FakeFcmTokenProvider(configured = false, currentToken = null),
        )
        val unconfiguredResult = unconfiguredCoordinator.registerDeviceIfNeeded()
        assertTrue(unconfiguredResult is Ok)
        assertEquals(PushRegistrationStatus.NOT_CONFIGURED, (unconfiguredResult as Ok).value.status)
        assertTrue(unconfiguredApi.registerRequests.isEmpty())
    }

    private fun errorResponseWithHeader(
        status: Int,
        headerName: String,
        headerValue: String,
        body: String,
    ): Response<RegisterDeviceResponseDto> {
        val rawResponse = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://api.kinetix.invalid/api/v1/notifications/devices").build())
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("Error")
            .headers(Headers.headersOf(headerName, headerValue))
            .build()
        return Response.error(body.toResponseBody("application/json".toMediaType()), rawResponse)
    }
}
