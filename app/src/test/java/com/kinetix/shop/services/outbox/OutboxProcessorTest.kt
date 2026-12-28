package com.kinetix.shop.services.outbox

import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.dto.profile.UserProfileResponseDto
import com.kinetix.shop.dto.review.CreatedDriverRatingResponseDto
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.fakes.FakeAnalyticsTracker
import com.kinetix.shop.fakes.FakeClock
import com.kinetix.shop.fakes.FakeCrashReporter
import com.kinetix.shop.fakes.FakeFeatureFlagProvider
import com.kinetix.shop.fakes.FakeIdentityApiService
import com.kinetix.shop.fakes.FakeOutboxStore
import com.kinetix.shop.fakes.FakeOutboxSyncScheduler
import com.kinetix.shop.fakes.FakeProfileCacheStore
import com.kinetix.shop.fakes.FakeReviewApiService
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.fakes.FakeSubmittedReviewStore
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import com.kinetix.shop.models.outbox.OutboxOperationType
import com.kinetix.shop.models.outbox.OutboxStatus
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.services.review.ReviewWriteErrorClassifier
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class OutboxProcessorTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val reviewWriteErrorClassifier = ReviewWriteErrorClassifier(errorParser)
    private val activeSession = StoredSession(
        accessToken = "acc-1",
        refreshToken = "ref-1",
        expiresAtEpochSeconds = 1_700_000_900L,
        accountId = AccountId(22L),
        principalId = PrincipalId("usr-22"),
        email = "buyer@kinetix.test",
    )

    @Test
    fun flushesPendingProfileUpdateAndRemovesOutboxEntryOnSuccess() = runTest {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val outboxStore = FakeOutboxStore(nowProvider = { clock.nowEpochSeconds() })
        outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.PROFILE_UPDATE,
            dedupeKey = "profile:22",
            payloadJson = """{"streetAddress":"Jl. Merdeka No. 1"}""",
        )
        val profileCacheStore = FakeProfileCacheStore()
        val analyticsTracker = FakeAnalyticsTracker()
        val apiService = FakeIdentityApiService().apply {
            updateProfileHandler = { _, _, _ ->
                Response.success(
                    UserProfileResponseDto(
                        id = 1L,
                        userId = 22L,
                        fullName = "Budi Santoso",
                        phoneNumber = "+628123456789",
                        streetAddress = "Jl. Merdeka No. 1",
                        city = "Jakarta",
                        postalCode = "10110",
                        avatarUrl = null,
                        latitude = -6.17,
                        longitude = 106.82,
                        geocodedAt = "2026-11-19T07:00:00Z",
                    )
                )
            }
        }
        val processor = OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = FakeSessionRepository(initialSession = activeSession),
            identityApiService = apiService,
            reviewApiService = FakeReviewApiService(),
            reviewWriteErrorClassifier = reviewWriteErrorClassifier,
            safeApiCaller = safeApiCaller,
            profileCacheStore = profileCacheStore,
            submittedReviewStore = FakeSubmittedReviewStore { clock.nowEpochSeconds() },
            outboxSyncScheduler = FakeOutboxSyncScheduler(),
            featureFlagProvider = FakeFeatureFlagProvider(),
            crashReporter = FakeCrashReporter(),
            analyticsTracker = analyticsTracker,
            json = json,
            clock = clock,
        )

        val outcome = processor.flushPendingEntries()

        assertEquals(OutboxFlushOutcome.COMPLETED, outcome)
        assertTrue(outboxStore.allEntries().isEmpty())
        assertEquals("Jl. Merdeka No. 1", profileCacheStore.getProfile(AccountId(22L))?.streetAddress)
        assertEquals("outbox_entry_synced", analyticsTracker.events.single().first)
    }

    @Test
    fun schedulesExponentialBackoffOnTransientNetworkFailureWithoutAttemptCapAndWithdrawsOptimisticProfileOn400() = runTest {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val outboxStore = FakeOutboxStore(nowProvider = { clock.nowEpochSeconds() })
        outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.PROFILE_UPDATE,
            dedupeKey = "profile:22",
            payloadJson = """{"streetAddress":"Jl. Merdeka No. 1"}""",
        )
        val profileCacheStore = FakeProfileCacheStore()
        val confirmedProfile = DeliveryProfile(
            id = 1L,
            accountId = AccountId(22L),
            fullName = "Budi Santoso",
            phoneNumber = "+628123456789",
            streetAddress = "Jl. Lama No. 10",
            city = "Jakarta",
            postalCode = "10110",
            avatarUrl = null,
            latitude = -6.17,
            longitude = 106.82,
            geocodedAt = "2026-11-19T07:00:00Z",
        )
        profileCacheStore.saveProfile(confirmedProfile)
        profileCacheStore.saveOptimisticProfile(
            confirmedProfile.copy(
                streetAddress = "Jl. Merdeka No. 1",
                isConfirmed = false,
            )
        )
        var return400 = false
        val apiService = FakeIdentityApiService().apply {
            updateProfileHandler = { _, _, _ ->
                if (!return400) {
                    throw IOException("Connection reset")
                }
                Response.error(
                    400,
                    """{"message":"Invalid postal code"}""".toResponseBody("application/json".toMediaType()),
                )
            }
        }
        val crashReporter = FakeCrashReporter()
        val syncScheduler = FakeOutboxSyncScheduler()
        val processor = OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = FakeSessionRepository(initialSession = activeSession),
            identityApiService = apiService,
            reviewApiService = FakeReviewApiService(),
            reviewWriteErrorClassifier = reviewWriteErrorClassifier,
            safeApiCaller = safeApiCaller,
            profileCacheStore = profileCacheStore,
            submittedReviewStore = FakeSubmittedReviewStore { clock.nowEpochSeconds() },
            outboxSyncScheduler = syncScheduler,
            featureFlagProvider = FakeFeatureFlagProvider(),
            crashReporter = crashReporter,
            analyticsTracker = FakeAnalyticsTracker(),
            json = json,
            clock = clock,
        )

        repeat(6) { attemptIndex ->
            val outcome = processor.flushPendingEntries()
            assertEquals(OutboxFlushOutcome.RETRY_LATER, outcome)
            val retriedEntry = outboxStore.allEntries().single()
            assertEquals(OutboxStatus.PENDING, retriedEntry.status)
            assertEquals(attemptIndex + 1, retriedEntry.attemptCount)
            clock.currentEpochSeconds = retriedEntry.nextAttemptAtEpochSeconds
        }
        assertTrue(syncScheduler.scheduleCount >= 6)

        return400 = true
        val permanentOutcome = processor.flushPendingEntries()
        assertEquals(OutboxFlushOutcome.COMPLETED, permanentOutcome)
        val failedEntry = outboxStore.allEntries().single()
        assertEquals(OutboxStatus.FAILED_PERMANENT, failedEntry.status)
        assertEquals(1, crashReporter.nonFatalExceptions.size)
        assertEquals("Jl. Lama No. 10", profileCacheStore.getProfile(AccountId(22L))?.streetAddress)
        assertEquals(true, profileCacheStore.getProfile(AccountId(22L))?.isConfirmed)
    }

    @Test
    fun recoversInFlightEntriesAndRestoresSessionBeforeFlushingInBackground() = runTest {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val outboxStore = FakeOutboxStore(nowProvider = { clock.nowEpochSeconds() })
        val entry = outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.PROFILE_UPDATE,
            dedupeKey = "profile:22",
            payloadJson = """{"city":"Surabaya"}""",
        )
        outboxStore.markInFlight(entry.entryId, entry.updatedAtEpochSeconds)

        val sessionRepository = FakeSessionRepository(initialSession = null).apply {
            restoreResult = Ok(activeSession)
        }
        val apiService = FakeIdentityApiService().apply {
            updateProfileHandler = { _, _, _ ->
                Response.success(
                    UserProfileResponseDto(
                        id = 1L,
                        userId = 22L,
                        fullName = "Budi Santoso",
                        phoneNumber = "+628123456789",
                        streetAddress = "Jl. Merdeka No. 1",
                        city = "Surabaya",
                        postalCode = "60111",
                        avatarUrl = null,
                        latitude = null,
                        longitude = null,
                        geocodedAt = null,
                    )
                )
            }
        }
        val processor = OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = sessionRepository,
            identityApiService = apiService,
            reviewApiService = FakeReviewApiService(),
            reviewWriteErrorClassifier = reviewWriteErrorClassifier,
            safeApiCaller = safeApiCaller,
            profileCacheStore = FakeProfileCacheStore(),
            submittedReviewStore = FakeSubmittedReviewStore { clock.nowEpochSeconds() },
            outboxSyncScheduler = FakeOutboxSyncScheduler(),
            featureFlagProvider = FakeFeatureFlagProvider(),
            crashReporter = FakeCrashReporter(),
            analyticsTracker = FakeAnalyticsTracker(),
            json = json,
            clock = clock,
        )

        val outcome = processor.flushPendingEntries()

        assertEquals(OutboxFlushOutcome.COMPLETED, outcome)
        assertTrue(outboxStore.allEntries().isEmpty())
    }

    @Test
    fun flushesProductReviewAndDriverRatingHonoring503RetryAfter409ReviewIdAnd422Isolation() = runTest {
        val clock = FakeClock(currentEpochSeconds = 1_700_000_000L)
        val outboxStore = FakeOutboxStore(nowProvider = { clock.nowEpochSeconds() })
        val submittedStore = FakeSubmittedReviewStore { clock.nowEpochSeconds() }
        val orderUuid = "8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a"
        val productKey = "usr-22:PRODUCT:$orderUuid:KOPI-1"
        val driverKey = "usr-22:DRIVER:$orderUuid"
        val badKey = "usr-22:PRODUCT:$orderUuid:BAD-SKU"

        submittedStore.saveQueued(
            targetKey = productKey,
            principalId = activeSession.principalId,
            orderId = OrderId(orderUuid),
            targetType = ReviewTargetType.PRODUCT_REVIEW,
            productSku = ProductSku("KOPI-1"),
            rating = 5,
            comment = "Mantap",
        )
        outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.PRODUCT_REVIEW_SUBMIT,
            dedupeKey = productKey,
            payloadJson = """{"order_id":"$orderUuid","product_id":"KOPI-1","rating":5,"comment":"Mantap"}""",
        )

        submittedStore.saveQueued(
            targetKey = driverKey,
            principalId = activeSession.principalId,
            orderId = OrderId(orderUuid),
            targetType = ReviewTargetType.DRIVER_RATING,
            productSku = null,
            rating = 4,
            comment = "Ramah",
        )
        outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.DRIVER_RATING_SUBMIT,
            dedupeKey = driverKey,
            payloadJson = """{"order_id":"$orderUuid","rating":4,"comment":"Ramah"}""",
        )

        submittedStore.saveQueued(
            targetKey = badKey,
            principalId = activeSession.principalId,
            orderId = OrderId(orderUuid),
            targetType = ReviewTargetType.PRODUCT_REVIEW,
            productSku = ProductSku("BAD-SKU"),
            rating = 5,
            comment = null,
        )
        outboxStore.enqueue(
            principalId = activeSession.principalId,
            operationType = OutboxOperationType.PRODUCT_REVIEW_SUBMIT,
            dedupeKey = badKey,
            payloadJson = """{"order_id":"$orderUuid","product_id":"BAD-SKU","rating":5}""",
        )

        var productAttempts = 0
        val reviewApi = FakeReviewApiService().apply {
            createProductReviewHandler = { _, request ->
                if (request.productId == "BAD-SKU") {
                    Response.error(
                        422,
                        """{"error":"UNPROCESSABLE_ENTITY","message":"Product was not purchased in this order."}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                } else {
                    productAttempts += 1
                    if (productAttempts == 1) {
                        val raw503 = okhttp3.Response.Builder()
                            .code(503)
                            .message("Service Unavailable")
                            .protocol(Protocol.HTTP_1_1)
                            .request(Request.Builder().url("https://api.kinetix.invalid/api/v1/reviews/products").build())
                            .headers(Headers.headersOf("Retry-After", "45"))
                            .build()
                        Response.error(
                            """{"error":"SERVICE_UNAVAILABLE","message":"order paused"}"""
                                .toResponseBody("application/json".toMediaType()),
                            raw503,
                        )
                    } else {
                        Response.success(
                            201,
                            CreatedProductReviewResponseDto(
                                id = "019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d",
                                productId = request.productId,
                                merchantPrincipalId = "merch-1",
                                rating = request.rating,
                                comment = request.comment,
                                createdAt = "2026-10-22T03:15:00Z",
                            ),
                        )
                    }
                }
            }
            createDriverRatingHandler = { _, _ ->
                Response.error(
                    409,
                    """{"error":"REQUEST_REFUSED","message":"already rated","review_id":"019a0b4f-0a1b-7c2d-8e3f-5a6b7c8d9e0f"}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
        }

        val crashReporter = FakeCrashReporter()
        val processor = OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = FakeSessionRepository(initialSession = activeSession),
            identityApiService = FakeIdentityApiService(),
            reviewApiService = reviewApi,
            reviewWriteErrorClassifier = reviewWriteErrorClassifier,
            safeApiCaller = safeApiCaller,
            profileCacheStore = FakeProfileCacheStore(),
            submittedReviewStore = submittedStore,
            outboxSyncScheduler = FakeOutboxSyncScheduler(),
            featureFlagProvider = FakeFeatureFlagProvider(),
            crashReporter = crashReporter,
            analyticsTracker = FakeAnalyticsTracker(),
            json = json,
            clock = clock,
        )

        val firstOutcome = processor.flushPendingEntries()
        assertEquals(OutboxFlushOutcome.RETRY_LATER, firstOutcome)

        val pendingProductEntry = outboxStore.allEntries().first { it.dedupeKey == productKey }
        assertEquals(OutboxStatus.PENDING, pendingProductEntry.status)
        assertEquals(1_700_000_045L, pendingProductEntry.nextAttemptAtEpochSeconds)

        val permanentBadEntry = outboxStore.allEntries().first { it.dedupeKey == badKey }
        assertEquals(OutboxStatus.FAILED_PERMANENT, permanentBadEntry.status)
        assertEquals(1, crashReporter.nonFatalExceptions.size)

        val recordsAfterFirst = (submittedStore.listByOrder(activeSession.principalId, OrderId(orderUuid)) as Ok).value
        val driverAfterFirst = recordsAfterFirst.first { it.targetType == ReviewTargetType.DRIVER_RATING }
        assertEquals(ReviewSyncStatus.CONFIRMED, driverAfterFirst.syncStatus)
        assertEquals(ReviewId("019a0b4f-0a1b-7c2d-8e3f-5a6b7c8d9e0f"), driverAfterFirst.reviewId)

        val badAfterFirst = recordsAfterFirst.first { it.productSku == ProductSku("BAD-SKU") }
        assertEquals(ReviewSyncStatus.FAILED_PERMANENT, badAfterFirst.syncStatus)
        assertEquals("UNPROCESSABLE_ENTITY", badAfterFirst.lastErrorCode)

        clock.currentEpochSeconds = 1_700_000_045L
        val secondOutcome = processor.flushPendingEntries()
        assertEquals(OutboxFlushOutcome.COMPLETED, secondOutcome)

        val recordsAfterSecond = (submittedStore.listByOrder(activeSession.principalId, OrderId(orderUuid)) as Ok).value
        val productConfirmed = recordsAfterSecond.first { it.productSku == ProductSku("KOPI-1") }
        assertEquals(ReviewSyncStatus.CONFIRMED, productConfirmed.syncStatus)
        assertEquals(ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"), productConfirmed.reviewId)
    }
}
