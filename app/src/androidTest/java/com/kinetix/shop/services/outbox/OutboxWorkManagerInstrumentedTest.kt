package com.kinetix.shop.services.outbox

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.kinetix.shop.core.config.AppConfig
import com.kinetix.shop.core.config.AppConfigCheckResult
import com.kinetix.shop.core.config.AppConfigInvalid
import com.kinetix.shop.core.config.AppConfigValid
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.dto.auth.CredentialsRequestDto
import com.kinetix.shop.dto.auth.CurrentSessionResponseDto
import com.kinetix.shop.dto.auth.LoginResponseDto
import com.kinetix.shop.dto.auth.LogoutRequestDto
import com.kinetix.shop.dto.auth.RefreshTokenRequestDto
import com.kinetix.shop.dto.auth.SessionTokensResponseDto
import com.kinetix.shop.dto.auth.TwoFactorCodePasswordRequestDto
import com.kinetix.shop.dto.auth.TwoFactorPasswordRequestDto
import com.kinetix.shop.dto.auth.TwoFactorSetupResponseDto
import com.kinetix.shop.dto.auth.TwoFactorStatusResponseDto
import com.kinetix.shop.dto.auth.VerifyTwoFactorRequestDto
import com.kinetix.shop.dto.profile.UserProfileResponseDto
import com.kinetix.shop.dto.review.CreateDriverRatingRequestDto
import com.kinetix.shop.dto.review.CreateProductReviewRequestDto
import com.kinetix.shop.dto.review.CreatedDriverRatingResponseDto
import com.kinetix.shop.dto.review.CreatedProductReviewResponseDto
import com.kinetix.shop.dto.review.MerchantReviewsResponseDto
import com.kinetix.shop.dto.review.MyOrderReviewsResponseDto
import com.kinetix.shop.dto.review.ProductReviewsResponseDto
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionState
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.outbox.OutboxOperationType
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.services.local.KinetixLedgerDatabase
import com.kinetix.shop.services.local.ProfileCacheStore
import com.kinetix.shop.services.local.RoomOutboxStore
import com.kinetix.shop.services.local.RoomSubmittedReviewStore
import com.kinetix.shop.services.remote.IdentityApiService
import com.kinetix.shop.services.remote.ReviewApiService
import com.kinetix.shop.services.review.ReviewWriteErrorClassifier
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.services.telemetry.AnalyticsTracker
import com.kinetix.shop.services.telemetry.CrashReporter
import dagger.Lazy
import java.io.IOException
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Response

@RunWith(AndroidJUnit4::class)
class OutboxWorkManagerInstrumentedTest {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val buyerSession = StoredSession(
        accessToken = "worker-access-token",
        refreshToken = "worker-refresh-token",
        expiresAtEpochSeconds = 1_800_000_900L,
        accountId = AccountId(77L),
        principalId = PrincipalId("buyer-77"),
        email = "worker@kinetix.shop",
        role = "customer",
    )

    @Test
    fun outboxFlushWorkerReturnsFailureWhenConfigurationIsInvalid() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var processorInvoked = false
        val worker = TestListenableWorkerBuilder<OutboxFlushWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker {
                        return OutboxFlushWorker(
                            appContext = appContext,
                            workerParams = workerParameters,
                            configCheckResult = AppConfigInvalid(persistentListOf("KINETIX_HTTP_BASE missing")),
                            outboxProcessor = Lazy {
                                processorInvoked = true
                                error("OutboxProcessor should not be instantiated when config is invalid")
                            },
                        )
                    }
                }
            )
            .build()

        val result = runBlocking { worker.doWork() }
        assertEquals(ListenableWorker.Result.failure(), result)
        assertTrue(!processorInvoked)
    }

    @Test
    fun outboxFlushWorkerFlushesQueuedProfileUpdateThroughRoomAndReturnsSuccess() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ledgerDb = Room.inMemoryDatabaseBuilder(context, KinetixLedgerDatabase::class.java).build()
        val clock = FixedClock(1_750_000_000L)
        val outboxStore = RoomOutboxStore(
            dao = ledgerDb.outboxDao(),
            clock = clock,
            json = json,
            crashReporter = NoOpCrashReporter(),
        )
        val submittedReviewStore = RoomSubmittedReviewStore(
            dao = ledgerDb.submittedReviewDao(),
            clock = clock,
            crashReporter = NoOpCrashReporter(),
        )
        val profileCache = InMemoryProfileCacheStore()
        val scheduler = RecordingOutboxSyncScheduler()
        val processor = buildProcessor(
            outboxStore = outboxStore,
            submittedReviewStore = submittedReviewStore,
            profileCacheStore = profileCache,
            scheduler = scheduler,
            clock = clock,
            identityApiService = StubIdentityApiService(
                onUpdateProfile = { accountId, _, _ ->
                    Response.success(
                        UserProfileResponseDto(
                            id = 1L,
                            userId = accountId,
                            fullName = "Wildan",
                            phoneNumber = "081234567890",
                            streetAddress = "Jl. Kemang Raya No. 8",
                            city = "Jakarta Selatan",
                            postalCode = "12730",
                            avatarUrl = null,
                            latitude = -6.26,
                            longitude = 106.81,
                            geocodedAt = "2026-12-28T00:00:00Z",
                        )
                    )
                },
            ),
        )

        try {
            runBlocking {
                outboxStore.enqueue(
                    principalId = buyerSession.principalId,
                    operationType = OutboxOperationType.PROFILE_UPDATE,
                    dedupeKey = "profile:77",
                    payloadJson = """{"streetAddress":"Jl. Kemang Raya No. 8"}""",
                )
                assertEquals(1, outboxStore.countPending())

                val worker = buildFlushWorker(
                    context = context,
                    configCheckResult = AppConfigValid(
                        AppConfig("https://api.kinetix.invalid", "wss://api.kinetix.invalid"),
                    ),
                    processor = processor,
                )
                val result = worker.doWork()

                assertEquals(ListenableWorker.Result.success(), result)
                assertEquals(0, outboxStore.countPending())
                assertEquals("Jl. Kemang Raya No. 8", profileCache.savedProfile?.streetAddress)
            }
        } finally {
            ledgerDb.close()
        }
    }

    @Test
    fun outboxFlushWorkerReturnsRetryOnTransientNetworkErrorAndReschedulesSync() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ledgerDb = Room.inMemoryDatabaseBuilder(context, KinetixLedgerDatabase::class.java).build()
        val clock = FixedClock(1_750_000_000L)
        val outboxStore = RoomOutboxStore(
            dao = ledgerDb.outboxDao(),
            clock = clock,
            json = json,
            crashReporter = NoOpCrashReporter(),
        )
        val submittedReviewStore = RoomSubmittedReviewStore(
            dao = ledgerDb.submittedReviewDao(),
            clock = clock,
            crashReporter = NoOpCrashReporter(),
        )
        val scheduler = RecordingOutboxSyncScheduler()
        val processor = buildProcessor(
            outboxStore = outboxStore,
            submittedReviewStore = submittedReviewStore,
            profileCacheStore = InMemoryProfileCacheStore(),
            scheduler = scheduler,
            clock = clock,
            identityApiService = StubIdentityApiService(
                onUpdateProfile = { _, _, _ ->
                    throw IOException("Network unavailable")
                },
            ),
        )

        try {
            runBlocking {
                outboxStore.enqueue(
                    principalId = buyerSession.principalId,
                    operationType = OutboxOperationType.PROFILE_UPDATE,
                    dedupeKey = "profile:77",
                    payloadJson = """{"city":"Bandung"}""",
                )

                val worker = buildFlushWorker(
                    context = context,
                    configCheckResult = AppConfigValid(
                        AppConfig("https://api.kinetix.invalid", "wss://api.kinetix.invalid"),
                    ),
                    processor = processor,
                )
                val result = worker.doWork()

                assertEquals(ListenableWorker.Result.retry(), result)
                assertEquals(1, outboxStore.countPending())
                assertEquals(1, scheduler.scheduleCalls)
                val stored = ledgerDb.outboxDao().findByDedupeKey("profile:77")
                assertEquals(1, stored?.attemptCount)
                assertEquals("PENDING", stored?.status)
            }
        } finally {
            ledgerDb.close()
        }
    }

    @Test
    fun workManagerOutboxSyncSchedulerEnqueuesUniqueConnectedNetworkWork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker? {
                        return null
                    }
                }
            )
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
        val workManager = WorkManager.getInstance(context)
        val scheduler = WorkManagerOutboxSyncScheduler(context)

        try {
            scheduler.scheduleSync()
            scheduler.scheduleSync()

            val infos = workManager
                .getWorkInfosForUniqueWork(WorkManagerOutboxSyncScheduler.UNIQUE_WORK_NAME)
                .get()

            assertEquals(1, infos.size)
            val info = infos.single()
            assertEquals(WorkInfo.State.ENQUEUED, info.state)
            assertEquals(NetworkType.CONNECTED, info.constraints.requiredNetworkType)
        } finally {
            workManager.cancelUniqueWork(WorkManagerOutboxSyncScheduler.UNIQUE_WORK_NAME).result.get()
        }
    }

    private fun buildFlushWorker(
        context: Context,
        configCheckResult: AppConfigCheckResult,
        processor: OutboxProcessor,
    ): OutboxFlushWorker {
        return TestListenableWorkerBuilder<OutboxFlushWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker {
                        return OutboxFlushWorker(
                            appContext = appContext,
                            workerParams = workerParameters,
                            configCheckResult = configCheckResult,
                            outboxProcessor = Lazy { processor },
                        )
                    }
                }
            )
            .build()
    }

    private fun buildProcessor(
        outboxStore: RoomOutboxStore,
        submittedReviewStore: RoomSubmittedReviewStore,
        profileCacheStore: ProfileCacheStore,
        scheduler: OutboxSyncScheduler,
        clock: Clock,
        identityApiService: IdentityApiService,
    ): OutboxProcessor {
        val errorParser = ApiErrorParser(json)
        return OutboxProcessor(
            outboxStore = outboxStore,
            sessionGateway = FixedSessionGateway(buyerSession),
            identityApiService = identityApiService,
            reviewApiService = UnusedReviewApiService(),
            reviewWriteErrorClassifier = ReviewWriteErrorClassifier(errorParser),
            safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser)),
            profileCacheStore = profileCacheStore,
            submittedReviewStore = submittedReviewStore,
            outboxSyncScheduler = scheduler,
            featureFlagProvider = EnabledFeatureFlags(),
            crashReporter = NoOpCrashReporter(),
            analyticsTracker = NoOpAnalyticsTracker(),
            json = json,
            clock = clock,
        )
    }

    private class FixedClock(
        private val epochSeconds: Long,
    ) : Clock {
        override fun nowEpochSeconds(): Long = epochSeconds
        override fun nowEpochMillis(): Long = epochSeconds * 1_000L
    }

    private class RecordingOutboxSyncScheduler : OutboxSyncScheduler {
        var scheduleCalls: Int = 0
            private set

        override fun scheduleSync() {
            scheduleCalls += 1
        }
    }

    private class FixedSessionGateway(
        private val session: StoredSession,
    ) : SessionExecutionGateway {
        override val sessionState: StateFlow<SessionState> = MutableStateFlow(SessionSignedIn(session))
        override val currentSession: StateFlow<StoredSession?> = MutableStateFlow(session)
        override suspend fun restoreSession(): Result<StoredSession?> = Ok(session)
        override suspend fun renewSession(failedAccessToken: String?): Result<StoredSession> = Ok(session)
        override suspend fun <T> withValidSession(action: suspend (StoredSession) -> Result<T>): Result<T> {
            return action(session)
        }
    }

    private class InMemoryProfileCacheStore : ProfileCacheStore {
        var savedProfile: DeliveryProfile? = null
            private set

        override suspend fun saveProfile(profile: DeliveryProfile) {
            savedProfile = profile
        }

        override suspend fun saveOptimisticProfile(profile: DeliveryProfile) {
            savedProfile = profile
        }

        override suspend fun getProfile(accountId: AccountId): DeliveryProfile? = savedProfile
        override suspend fun getConfirmedProfile(accountId: AccountId): DeliveryProfile? = savedProfile
        override suspend fun withdrawOptimisticProfile(accountId: AccountId) {
            savedProfile = null
        }

        override suspend fun clearProfile(accountId: AccountId) {
            savedProfile = null
        }
    }

    private class EnabledFeatureFlags : FeatureFlagProvider {
        override fun isForceUpdateRequired(currentVersionCode: Int): Boolean = false
        override fun isCheckoutEnabled(): Boolean = true
        override fun isWalletTopUpEnabled(): Boolean = true
        override fun isLiveTrackingEnabled(): Boolean = true
        override fun isOutboxSyncEnabled(): Boolean = true
        override suspend fun refreshFlags(): Boolean = true
    }

    private class NoOpCrashReporter : CrashReporter {
        override fun setUserPrincipal(principalId: PrincipalId?) = Unit
        override fun setCustomKey(key: String, value: String) = Unit
        override fun recordBreadcrumb(category: String, message: String) = Unit
        override fun recordNonFatal(throwable: Throwable, contextMap: Map<String, String>) = Unit
    }

    private class NoOpAnalyticsTracker : AnalyticsTracker {
        override fun setUserPrincipal(principalId: PrincipalId?) = Unit
        override fun logEvent(name: String, params: Map<String, String>) = Unit
    }

    private class StubIdentityApiService(
        private val onUpdateProfile: suspend (Long, String, JsonObject) -> Response<UserProfileResponseDto>,
    ) : IdentityApiService {
        override suspend fun register(request: CredentialsRequestDto, turnstileToken: String?): Response<SessionTokensResponseDto> =
            error("Unused")

        override suspend fun login(request: CredentialsRequestDto, turnstileToken: String?): Response<LoginResponseDto> =
            error("Unused")

        override suspend fun refresh(request: RefreshTokenRequestDto): Response<SessionTokensResponseDto> =
            error("Unused")

        override suspend fun verifyTwoFactor(request: VerifyTwoFactorRequestDto): Response<SessionTokensResponseDto> =
            error("Unused")

        override suspend fun me(bearerToken: String): Response<CurrentSessionResponseDto> =
            error("Unused")

        override suspend fun logout(bearerToken: String, request: LogoutRequestDto): Response<Unit> =
            error("Unused")

        override suspend fun setupTwoFactor(accountId: Long, bearerToken: String, request: TwoFactorPasswordRequestDto): Response<TwoFactorSetupResponseDto> =
            error("Unused")

        override suspend fun enableTwoFactor(accountId: Long, bearerToken: String, request: TwoFactorCodePasswordRequestDto): Response<TwoFactorStatusResponseDto> =
            error("Unused")

        override suspend fun disableTwoFactor(accountId: Long, bearerToken: String, request: TwoFactorCodePasswordRequestDto): Response<TwoFactorStatusResponseDto> =
            error("Unused")

        override suspend fun getProfile(accountId: Long, bearerToken: String): Response<UserProfileResponseDto> =
            error("Unused")

        override suspend fun updateProfile(
            accountId: Long,
            bearerToken: String,
            body: JsonObject,
        ): Response<UserProfileResponseDto> {
            return onUpdateProfile(accountId, bearerToken, body)
        }
    }

    private class UnusedReviewApiService : ReviewApiService {
        override suspend fun listProductReviews(productSku: String, page: Int): Response<ProductReviewsResponseDto> =
            error("Unused")

        override suspend fun listMerchantReviews(merchantPrincipalId: String, page: Int): Response<MerchantReviewsResponseDto> =
            error("Unused")

        override suspend fun getMyOrderReviews(bearerToken: String, orderId: String): Response<MyOrderReviewsResponseDto> =
            error("Unused")

        override suspend fun createProductReview(bearerToken: String, request: CreateProductReviewRequestDto): Response<CreatedProductReviewResponseDto> =
            error("Unused")

        override suspend fun createDriverRating(bearerToken: String, request: CreateDriverRatingRequestDto): Response<CreatedDriverRatingResponseDto> =
            error("Unused")
    }
}
