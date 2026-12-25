package com.kinetix.shop.repositories.wallet

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpGatewayRefusedFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.wallet.PaymentInstructionsDto
import com.kinetix.shop.dto.wallet.TopUpMethodPolicyDto
import com.kinetix.shop.dto.wallet.TopUpPolicyResponseDto
import com.kinetix.shop.dto.wallet.TopUpResponseDto
import com.kinetix.shop.dto.wallet.WalletBalanceResponseDto
import com.kinetix.shop.fakes.FakePaymentApiService
import com.kinetix.shop.fakes.FakePendingTransactionStore
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.VirtualAccountBank
import java.math.BigDecimal
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class WalletRepositoryImplTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = TopUpErrorClassifier(errorParser)

    private fun buyerSession(
        role: String = "customer",
    ): StoredSession {
        return StoredSession(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresAtEpochSeconds = 2_000_000_000L,
            accountId = AccountId(10L),
            principalId = PrincipalId("buyer-1"),
            email = "buyer@kinetix.test",
            role = role,
        )
    }

    @Test
    fun refusesNonBuyerRoleWithoutCallingPaymentAndDecodesWalletAndLivePolicyWithFeeMath() = runTest {
        val api = FakePaymentApiService()
        val store = FakePendingTransactionStore()
        val sellerSessionRepo = FakeSessionRepository(buyerSession(role = "seller"))
        val sellerRepo = WalletRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = sellerSessionRepo,
            pendingTransactionStore = store,
            errorClassifier = errorClassifier,
            requestIdGenerator = FakeRequestIdGenerator(),
            json = json,
        )

        val roleRefused = sellerRepo.getWalletBalance() as Err
        assertEquals(ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"), roleRefused.failure)
        assertTrue(api.balanceCalls.isEmpty())

        val policyRefused = sellerRepo.getTopUpPolicy() as Err
        assertEquals(ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"), policyRefused.failure)
        assertTrue(api.policyCalls.isEmpty())

        val buyerSessionRepo = FakeSessionRepository(buyerSession(role = "customer"))
        api.balanceHandler = {
            Response.success(
                WalletBalanceResponseDto(
                    id = null,
                    ownerPrincipalId = "buyer-1",
                    ownerType = "CUSTOMER",
                    exists = false,
                    availableBalance = JsonPrimitive(0),
                    heldOrPendingBalance = JsonPrimitive(0),
                    currency = "IDR",
                )
            )
        }
        api.policyHandler = {
            Response.success(
                TopUpPolicyResponseDto(
                    currency = "IDR",
                    maximumAmount = JsonPrimitive("2000000.00"),
                    maximumWalletBalance = JsonPrimitive("2000000.00"),
                    maximumPendingCount = 1,
                    activePendingCount = 1L,
                    activePendingReferenceNumber = "TOPUP-active-1",
                    methods = mapOf(
                        "MIDTRANS_VA" to TopUpMethodPolicyDto(
                            minimumAmount = JsonPrimitive("20000.00"),
                            adminFeeType = "FLAT",
                            adminFeeAmount = JsonPrimitive("4500.00"),
                            adminFeeBps = 0,
                            expiryMinutes = 120,
                            supportedBanks = listOf("BCA", "BNI", "BRI", "CIMB", "PERMATA"),
                        ),
                        "MIDTRANS_QRIS" to TopUpMethodPolicyDto(
                            minimumAmount = JsonPrimitive("1000.00"),
                            adminFeeType = "PERCENTAGE_BPS_CEIL",
                            adminFeeAmount = JsonPrimitive("0.00"),
                            adminFeeBps = 70,
                            expiryMinutes = 15,
                            supportedBanks = emptyList(),
                        ),
                    ),
                )
            )
        }
        val buyerRepo = WalletRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = buyerSessionRepo,
            pendingTransactionStore = store,
            errorClassifier = errorClassifier,
            requestIdGenerator = FakeRequestIdGenerator(),
            json = json,
        )

        val wallet = (buyerRepo.getWalletBalance() as Ok).value
        assertEquals(false, wallet.exists)
        assertEquals(BigDecimal.ZERO, wallet.availableBalance)

        val policy = (buyerRepo.getTopUpPolicy() as Ok).value
        assertTrue(policy.isPendingSlotFull)
        assertEquals(TopUpReference("TOPUP-active-1"), policy.activePendingReferenceNumber)
        val vaPolicy = policy.methodPolicy(TopUpPaymentMethod.MIDTRANS_VA)!!
        val qrisPolicy = policy.methodPolicy(TopUpPaymentMethod.MIDTRANS_QRIS)!!
        assertEquals(BigDecimal("4500.00"), vaPolicy.estimateAdminFee(BigDecimal("150000")))
        assertEquals(BigDecimal("1750"), qrisPolicy.estimateAdminFee(BigDecimal("250000")))
        assertEquals(BigDecimal("11"), qrisPolicy.estimateAdminFee(BigDecimal("1500")))
    }

    @Test
    fun persistsLedgerBeforeSendingRefusesWhenLedgerUnavailableAndReplaysExactBodyOnUnknownOutcome() = runTest {
        val api = FakePaymentApiService()
        val store = FakePendingTransactionStore()
        val ids = FakeRequestIdGenerator("idem-qris-1")
        val repo = WalletRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(buyerSession()),
            pendingTransactionStore = store,
            errorClassifier = errorClassifier,
            requestIdGenerator = ids,
            json = json,
        )

        val invalidZero = repo.startTopUp(
            CreateTopUpInput(0L, TopUpPaymentMethod.MIDTRANS_QRIS, null)
        ) as Err
        assertEquals(ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID), invalidZero.failure)

        val missingBank = repo.startTopUp(
            CreateTopUpInput(50_000L, TopUpPaymentMethod.MIDTRANS_VA, null)
        ) as Err
        assertEquals(ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_REQUIRED), missingBank.failure)

        val extraBank = repo.startTopUp(
            CreateTopUpInput(50_000L, TopUpPaymentMethod.MIDTRANS_QRIS, VirtualAccountBank.BCA)
        ) as Err
        assertEquals(ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_NOT_ALLOWED), extraBank.failure)

        store.forcedFailure = StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE)
        val ledgerBlocked = repo.startTopUp(
            CreateTopUpInput(100_000L, TopUpPaymentMethod.MIDTRANS_QRIS, null)
        ) as Err
        assertEquals(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE), ledgerBlocked.failure)
        assertTrue(api.createTopUpCalls.isEmpty())

        store.forcedFailure = null
        var attempt = 0
        api.createTopUpHandler = { _, _, _ ->
            attempt += 1
            if (attempt == 1) {
                Response.error(
                    503,
                    """{"error":"the payment ledger could not be reached; try again"}"""
                        .toResponseBody("application/json".toMediaType()),
                )
            } else {
                Response.success(
                    202,
                    TopUpResponseDto(
                        referenceNumber = "TOPUP-qris-1",
                        status = "PENDING",
                        amount = JsonPrimitive(100000),
                        adminFee = JsonPrimitive(700),
                        totalAmount = JsonPrimitive(100700),
                        paymentMethod = "MIDTRANS_QRIS",
                        instructions = PaymentInstructionsDto(
                            bank = null,
                            virtualAccountNumber = null,
                            qrCodeUrl = "https://payments.example.com/qris/1",
                            expiresAt = "2026-10-22 10:30:00",
                        ),
                    ),
                )
            }
        }

        val firstOutcome = repo.startTopUp(
            CreateTopUpInput(100_000L, TopUpPaymentMethod.MIDTRANS_QRIS, null)
        ) as Err
        assertTrue(firstOutcome.failure is UnknownOutcomeFailure)
        val storedUnknown = store.records["idem-qris-1"]!!
        assertEquals(PendingTransactionState.UNKNOWN_OUTCOME, storedUnknown.state)
        assertEquals("""{"amount":100000,"paymentMethod":"MIDTRANS_QRIS"}""", storedUnknown.requestBodyJson)

        val replayOutcome = (repo.retryPendingTopUp(IdempotencyKey("idem-qris-1")) as Ok).value
        assertEquals(TopUpReference("TOPUP-qris-1"), replayOutcome.referenceNumber)
        assertEquals(BigDecimal("700"), replayOutcome.adminFee)
        assertEquals(BigDecimal("100700"), replayOutcome.totalAmount)
        assertEquals(2, api.createTopUpCalls.size)
        assertEquals(api.createTopUpCalls[0].second, api.createTopUpCalls[1].second)
        assertEquals(api.createTopUpCalls[0].third, api.createTopUpCalls[1].third)
        assertEquals(PendingTransactionState.AWAITING_SETTLEMENT, store.records["idem-qris-1"]!!.state)
    }

    @Test
    fun handles502Refused503Pending422Limits409ConflictCancelAndStatusTransitions() = runTest {
        val api = FakePaymentApiService()
        val store = FakePendingTransactionStore()
        val ids = FakeRequestIdGenerator().apply {
            queuedIds.addAll(listOf("key-502", "key-503", "key-422-min", "key-422-pending", "key-409", "key-unknown", "key-cancel"))
        }
        val repo = WalletRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(buyerSession()),
            pendingTransactionStore = store,
            errorClassifier = errorClassifier,
            requestIdGenerator = ids,
            json = json,
        )

        api.createTopUpHandler = { _, _, _ ->
            Response.error(
                502,
                """{"error":"gateway refused","referenceNumber":"TOPUP-502"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val refused = repo.startTopUp(CreateTopUpInput(50_000L, TopUpPaymentMethod.MIDTRANS_VA, VirtualAccountBank.BCA)) as Err
        assertEquals(TopUpGatewayRefusedFailure("TOPUP-502"), refused.failure)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["key-502"]!!.state)
        assertEquals("FAILED", store.records["key-502"]!!.lastKnownStatus)

        api.createTopUpHandler = { _, _, _ ->
            Response.error(
                503,
                """{"error":"gateway unknown","referenceNumber":"TOPUP-503"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val pending503 = repo.startTopUp(CreateTopUpInput(75_000L, TopUpPaymentMethod.MIDTRANS_VA, VirtualAccountBank.BNI)) as Err
        assertEquals(TopUpGatewayPendingFailure("TOPUP-503"), pending503.failure)
        assertEquals(PendingTransactionState.AWAITING_SETTLEMENT, store.records["key-503"]!!.state)
        assertEquals(TopUpReference("TOPUP-503"), store.records["key-503"]!!.referenceNumber)

        val cannotDismiss = repo.dismissPendingTopUp(IdempotencyKey("key-503")) as Err
        assertEquals(ConflictFailure("TOP_UP_CANNOT_CANCEL"), cannotDismiss.failure)

        api.createTopUpHandler = { _, _, _ ->
            Response.error(
                422,
                """{"error":"the minimum virtual-account top-up is IDR 20,000","code":"TOP_UP_AMOUNT_BELOW_MINIMUM","limit":"20000"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val minErr = repo.startTopUp(CreateTopUpInput(10_000L, TopUpPaymentMethod.MIDTRANS_VA, VirtualAccountBank.BCA)) as Err
        assertEquals(TopUpLimitExceededFailure("TOP_UP_AMOUNT_BELOW_MINIMUM", "20000", null), minErr.failure)
        assertNull(store.records["key-422-min"])

        api.createTopUpHandler = { _, _, _ ->
            Response.error(
                422,
                """{"error":"already pending","code":"PENDING_TOP_UP_LIMIT_EXCEEDED","limit":"1","referenceNumber":"TOPUP-503"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val pendingLimitErr = repo.startTopUp(CreateTopUpInput(50_000L, TopUpPaymentMethod.MIDTRANS_QRIS, null)) as Err
        assertEquals(TopUpLimitExceededFailure("PENDING_TOP_UP_LIMIT_EXCEEDED", "1", "TOPUP-503"), pendingLimitErr.failure)
        assertNull(store.records["key-422-pending"])

        api.createTopUpHandler = { _, _, _ ->
            Response.error(
                409,
                """{"error":"key reused"}""".toResponseBody("application/json".toMediaType()),
            )
        }
        val conflictErr = repo.startTopUp(CreateTopUpInput(20_000L, TopUpPaymentMethod.MIDTRANS_QRIS, null)) as Err
        assertEquals(ConflictFailure("IDEMPOTENCY_KEY_REUSED"), conflictErr.failure)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["key-409"]!!.state)

        api.createTopUpHandler = { _, _, _ ->
            Response.error(500, """{"error":"internal"}""".toResponseBody("application/json".toMediaType()))
        }
        repo.startTopUp(CreateTopUpInput(30_000L, TopUpPaymentMethod.MIDTRANS_QRIS, null))
        assertEquals(PendingTransactionState.UNKNOWN_OUTCOME, store.records["key-unknown"]!!.state)
        assertTrue(repo.dismissPendingTopUp(IdempotencyKey("key-unknown")) is Ok)

        api.cancelTopUpHandler = { _, ref ->
            Response.error(
                503,
                """{"error":"cannot confirm cancel","referenceNumber":"$ref"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val cancelUnavailable = repo.cancelTopUp(TopUpReference("TOPUP-503"), IdempotencyKey("key-503")) as Err
        assertEquals(UnavailableFailure("TOP_UP_CANCEL_UNAVAILABLE", null), cancelUnavailable.failure)
        assertEquals(PendingTransactionState.AWAITING_SETTLEMENT, store.records["key-503"]!!.state)

        api.cancelTopUpHandler = { _, ref ->
            Response.error(
                409,
                """{"error":"already settled","code":"TOP_UP_NOT_CANCELLABLE","referenceNumber":"$ref","status":"SUCCESS"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val notCancellable = repo.cancelTopUp(TopUpReference("TOPUP-503"), IdempotencyKey("key-503")) as Err
        assertEquals(TopUpNotCancellableFailure("TOPUP-503", "SUCCESS"), notCancellable.failure)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["key-503"]!!.state)
        assertEquals("SUCCESS", store.records["key-503"]!!.lastKnownStatus)

        api.createTopUpHandler = { _, _, _ ->
            Response.success(
                202,
                TopUpResponseDto(
                    referenceNumber = "TOPUP-CANCEL-1",
                    status = "PENDING",
                    amount = JsonPrimitive(50000),
                    adminFee = JsonPrimitive(4500),
                    totalAmount = JsonPrimitive(54500),
                    paymentMethod = "MIDTRANS_VA",
                    instructions = PaymentInstructionsDto("BCA", "700123", null, "2026-10-23 12:15:00"),
                ),
            )
        }
        assertTrue(repo.startTopUp(CreateTopUpInput(50_000L, TopUpPaymentMethod.MIDTRANS_VA, VirtualAccountBank.BCA)) is Ok)

        api.cancelTopUpHandler = { _, ref ->
            Response.success(
                TopUpResponseDto(
                    referenceNumber = ref,
                    status = "CANCELLED",
                    amount = JsonPrimitive(50000),
                    adminFee = JsonPrimitive(4500),
                    totalAmount = JsonPrimitive(54500),
                    paymentMethod = "MIDTRANS_VA",
                    instructions = null,
                )
            )
        }
        val cancelled = (repo.cancelTopUp(TopUpReference("TOPUP-CANCEL-1"), IdempotencyKey("key-cancel")) as Ok).value
        assertEquals(TopUpStatus.CANCELLED, cancelled.status)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["key-cancel"]!!.state)
        assertEquals("CANCELLED", store.records["key-cancel"]!!.lastKnownStatus)

        api.topUpStatusHandler = { _, _ ->
            Response.error(404, """{"error":"not found"}""".toResponseBody("application/json".toMediaType()))
        }
        val notFound = repo.refreshTopUpStatus(TopUpReference("TOPUP-404"), null) as Err
        assertEquals(NotFoundFailure("TOP_UP_NOT_FOUND"), notFound.failure)
    }
}
