package com.kinetix.shop.repositories.review

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.dto.review.MyOrderDriverRatingDto
import com.kinetix.shop.dto.review.MyOrderProductReviewDto
import com.kinetix.shop.dto.review.MyOrderReviewsResponseDto
import com.kinetix.shop.dto.review.ProductReviewsResponseDto
import com.kinetix.shop.dto.review.ReviewItemDto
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
import com.kinetix.shop.models.outbox.OutboxOperationType
import com.kinetix.shop.models.review.CreateDriverRatingInput
import com.kinetix.shop.models.review.CreateProductReviewInput
import com.kinetix.shop.models.review.ReviewSubmissionConfirmed
import com.kinetix.shop.models.review.ReviewSubmissionQueued
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.services.outbox.OutboxProcessor
import com.kinetix.shop.services.review.ReviewWriteErrorClassifier
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class ReviewRepositoryImplTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val classifier = ReviewWriteErrorClassifier(errorParser)
    private val orderUuid = "8d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1a"
    private val activeSession = StoredSession(
        accessToken = "acc-1",
        refreshToken = "ref-1",
        expiresAtEpochSeconds = 1_700_000_900L,
        accountId = AccountId(12L),
        principalId = PrincipalId("buyer-12"),
        email = "buyer@kinetix.test",
    )

    private fun createRepository(
        apiService: FakeReviewApiService,
        outboxStore: FakeOutboxStore = FakeOutboxStore(),
        submittedStore: FakeSubmittedReviewStore = FakeSubmittedReviewStore(),
        scheduler: FakeOutboxSyncScheduler = FakeOutboxSyncScheduler(),
        clock: FakeClock = FakeClock(1_700_000_000L),
    ): ReviewRepositoryImpl {
        val sessionRepo = FakeSessionRepository(activeSession)
        val processor = OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = sessionRepo,
            identityApiService = FakeIdentityApiService(),
            reviewApiService = apiService,
            reviewWriteErrorClassifier = classifier,
            safeApiCaller = safeApiCaller,
            profileCacheStore = FakeProfileCacheStore(),
            submittedReviewStore = submittedStore,
            outboxSyncScheduler = scheduler,
            featureFlagProvider = FakeFeatureFlagProvider(),
            crashReporter = FakeCrashReporter(),
            analyticsTracker = FakeAnalyticsTracker(),
            json = json,
            clock = clock,
        )
        return ReviewRepositoryImpl(
            apiService = apiService,
            safeApiCaller = safeApiCaller,
            sessionRepository = sessionRepo,
            submittedReviewStore = submittedStore,
            outboxStore = outboxStore,
            outboxProcessor = processor,
            outboxSyncScheduler = scheduler,
            reviewWriteErrorClassifier = classifier,
            json = json,
            clock = clock,
        )
    }

    @Test
    fun getProductReviewsMapsRatingSummaryAndItems() = runTest {
        val apiService = FakeReviewApiService().apply {
            listProductReviewsHandler = { sku, page ->
                Response.success(
                    ProductReviewsResponseDto(
                        productId = sku,
                        averageRating = 4.8,
                        totalReviews = 12,
                        data = listOf(
                            ReviewItemDto(
                                id = "rev-1",
                                productId = sku,
                                rating = 5,
                                comment = "Fast shipping and solid build",
                                createdAt = "2026-10-19T08:00:00Z",
                                merchantPrincipalId = "merch-1",
                            )
                        ),
                        currentPage = page,
                        lastPage = 2,
                    )
                )
            }
        }
        val repository = createRepository(apiService)

        val result = repository.getProductReviews(ProductSku("SKU-1"), page = 1)
        assertTrue(result is Ok)
        val page = (result as Ok).value
        assertEquals(4.8, page.averageRating, 0.001)
        assertEquals(12, page.totalReviews)
        assertEquals(1, page.items.size)
        assertEquals("rev-1", page.items.first().id.value)
    }

    @Test
    fun stripsNulCharactersPersistsReviewIdOn201AndValidatesInputsClientSide() = runTest {
        val apiService = FakeReviewApiService().apply {
            createProductReviewHandler = { _, req ->
                Response.success(
                    201,
                    CreatedProductReviewResponseDto(
                        id = "019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d",
                        productId = req.productId,
                        merchantPrincipalId = "merch-1",
                        rating = req.rating,
                        comment = req.comment,
                        createdAt = "2026-10-22T03:15:00Z",
                    ),
                )
            }
        }
        val submittedStore = FakeSubmittedReviewStore()
        val repository = createRepository(apiService = apiService, submittedStore = submittedStore)

        val invalidUuid = repository.submitProductReview(
            CreateProductReviewInput(
                orderId = OrderId("ORD-2026-4812"),
                productSku = ProductSku("KOPI-1"),
                rating = 5,
                comment = "Great",
            )
        ) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.REVIEW_ORDER_ID_INVALID),
            invalidUuid.failure,
        )

        val invalidRating = repository.submitProductReview(
            CreateProductReviewInput(
                orderId = OrderId(orderUuid),
                productSku = ProductSku("KOPI-1"),
                rating = 0,
                comment = "Great",
            )
        ) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.REVIEW_RATING_INVALID),
            invalidRating.failure,
        )

        val tooLongComment = repository.submitProductReview(
            CreateProductReviewInput(
                orderId = OrderId(orderUuid),
                productSku = ProductSku("KOPI-1"),
                rating = 5,
                comment = "a".repeat(1_001),
            )
        ) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.REVIEW_COMMENT_TOO_LONG),
            tooLongComment.failure,
        )
        assertTrue(apiService.submittedProductReviews.isEmpty())

        val ok = repository.submitProductReview(
            CreateProductReviewInput(
                orderId = OrderId(orderUuid.uppercase()),
                productSku = ProductSku("KOPI-1"),
                rating = 5,
                comment = "  Fresh\u0000 roast  ",
            )
        ) as Ok
        val confirmed = ok.value as ReviewSubmissionConfirmed
        assertFalse(confirmed.alreadySubmitted)
        assertEquals(ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"), confirmed.record.reviewId)
        assertEquals("Fresh roast", apiService.submittedProductReviews.single().comment)
        assertEquals(orderUuid, apiService.submittedProductReviews.single().orderId)
        assertEquals(1, submittedStore.allRecords().size)
    }

    @Test
    fun treats409WithReviewIdAsDoneQueuesOnNetworkFailureAndRefuses422WithoutQueueing() = runTest {
        val outboxStore = FakeOutboxStore()
        val submittedStore = FakeSubmittedReviewStore()
        val scheduler = FakeOutboxSyncScheduler()
        var driverMode = "network_error"
        val apiService = FakeReviewApiService().apply {
            createProductReviewHandler = { _, _ ->
                Response.error(
                    409,
                    """{"error":"REQUEST_REFUSED","message":"already reviewed","review_id":"019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            }
            createDriverRatingHandler = { _, _ ->
                when (driverMode) {
                    "network_error" -> throw IOException("offline")
                    else -> Response.error(
                        422,
                        """{"error":"UNPROCESSABLE_ENTITY","message":"Order records no courier who delivered it."}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                }
            }
        }
        val repository = createRepository(
            apiService = apiService,
            outboxStore = outboxStore,
            submittedStore = submittedStore,
            scheduler = scheduler,
        )

        val conflictOutcome = (repository.submitProductReview(
            CreateProductReviewInput(
                orderId = OrderId(orderUuid),
                productSku = ProductSku("KOPI-1"),
                rating = 5,
                comment = null,
            )
        ) as Ok).value as ReviewSubmissionConfirmed
        assertTrue(conflictOutcome.alreadySubmitted)
        assertEquals(ReviewId("019a0b4e-6f2d-7c3a-9b1e-4d5f6a7b8c9d"), conflictOutcome.record.reviewId)
        assertEquals(0, outboxStore.allEntries().size)

        val queuedOutcome = (repository.submitDriverRating(
            CreateDriverRatingInput(
                orderId = OrderId(orderUuid),
                rating = 4,
                comment = "On time",
            )
        ) as Ok).value as ReviewSubmissionQueued
        assertEquals(ReviewSyncStatus.QUEUED, queuedOutcome.record.syncStatus)
        assertNull(queuedOutcome.record.reviewId)
        assertEquals(1, outboxStore.allEntries().size)
        assertEquals(OutboxOperationType.DRIVER_RATING_SUBMIT, outboxStore.allEntries().single().operationType)
        assertEquals(1, scheduler.scheduleCount)

        driverMode = "refused_422"
        val refused = repository.submitDriverRating(
            CreateDriverRatingInput(
                orderId = OrderId("9d4f2a6c-1b3e-4c7d-9a5f-0e2b4c6d8f1b"),
                rating = 4,
                comment = "On time",
            )
        ) as Err
        assertTrue(refused.failure is ValidationFailure)
        assertEquals("UNPROCESSABLE_ENTITY", (refused.failure as ValidationFailure).code)
        assertEquals(1, outboxStore.allEntries().size)
    }

    @Test
    fun syncsServerSubmittedReviewsForOrderAndFailsOpenToLocalStoreWhenOffline() = runTest {
        val outboxStore = FakeOutboxStore()
        val submittedStore = FakeSubmittedReviewStore()
        var failNetwork = false
        val apiService = FakeReviewApiService().apply {
            getMyOrderReviewsHandler = { _, id ->
                if (failNetwork) {
                    throw IOException("offline")
                }
                Response.success(
                    MyOrderReviewsResponseDto(
                        orderId = id,
                        productReviews = listOf(
                            MyOrderProductReviewDto(
                                id = "rev-prod-1",
                                productId = "KOPI-1",
                                merchantPrincipalId = "merch-1",
                                rating = 5,
                                comment = "Mantap",
                                createdAt = "2026-12-28T00:00:00Z",
                            )
                        ),
                        driverRating = MyOrderDriverRatingDto(
                            id = "rev-drv-1",
                            driverPrincipalId = "drv-1",
                            rating = 4,
                            comment = "Cepat",
                            createdAt = "2026-12-28T00:00:00Z",
                        ),
                    )
                )
            }
        }
        val repository = createRepository(
            apiService = apiService,
            outboxStore = outboxStore,
            submittedStore = submittedStore,
            scheduler = FakeOutboxSyncScheduler(),
        )

        val synced = (repository.syncMyOrderReviews(OrderId(orderUuid)) as Ok).value
        assertEquals(2, synced.size)
        assertEquals(2, submittedStore.allRecords().size)

        failNetwork = true
        val offlineFallback = (repository.syncMyOrderReviews(OrderId(orderUuid)) as Ok).value
        assertEquals(2, offlineFallback.size)
    }
}
