package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.dto.checkout.OrderItemResponseDto
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.dto.checkout.WaitingRoomStatusDto
import com.kinetix.shop.fakes.FakeOrderApiService
import com.kinetix.shop.fakes.FakePendingTransactionStore
import com.kinetix.shop.fakes.FakeRequestIdGenerator
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.transaction.PendingTransactionState
import java.math.BigDecimal
import java.net.SocketTimeoutException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class CheckoutRepositoryImplTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val classifier = CheckoutErrorClassifier(errorParser)

    private val buyerSession = StoredSession(
        accessToken = "acc-buyer-1",
        refreshToken = "ref-buyer-1",
        expiresAtEpochSeconds = 2_000_000_000L,
        accountId = AccountId(10L),
        principalId = PrincipalId("buyer-1"),
        email = "buyer@kinetix.test",
        role = "customer",
    )

    private val sampleInput = CheckoutInput(
        shippingAddress = "Jl. Contoh Raya No. 12, Jakarta Pusat 10310",
        recipientName = "Siti Rahmawati",
        recipientPhone = "081200001234",
        shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
        voucherCode = "HEMAT10",
    )

    private fun sampleOrderDto(
        status: String = "PAID",
    ): OrderResponseDto {
        return OrderResponseDto(
            id = "0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f",
            orderNumber = "ORD-20261022-7F3A9C1B",
            customerPrincipalId = "buyer-1",
            merchantPrincipalId = "merchant-1",
            driverPrincipalId = null,
            status = status,
            subtotal = JsonPrimitive(202000),
            discountAmount = JsonPrimitive(20200),
            appliedVoucher = "HEMAT10",
            finalTotal = JsonPrimitive(193800),
            shippingAddress = sampleInput.shippingAddress,
            shippingServiceTier = "KINETIX_REGULAR",
            baseShippingFee = JsonPrimitive(12000),
            shippingDiscount = JsonPrimitive(0),
            finalShippingFee = JsonPrimitive(12000),
            distanceKm = 7.42,
            shippingQuoteBasis = "DISTANCE_QUOTED",
            createdAt = "2026-10-22T03:15:07.4829137Z",
            items = listOf(
                OrderItemResponseDto(
                    id = "line-1",
                    productId = "KOPI-ARABIKA-250",
                    productTitle = "Kopi Arabika Gayo 250 g",
                    unitPrice = JsonPrimitive(85000),
                    quantity = 2,
                    lineSubtotal = JsonPrimitive(170000),
                )
            ),
        )
    }

    @Test
    fun writesLedgerBeforeSendRefusesSecondPendingAttemptAndReplaysExactStoredBytesOnRetry() = runTest {
        val api = FakeOrderApiService()
        val store = FakePendingTransactionStore()
        val idGenerator = FakeRequestIdGenerator().apply {
            queuedIds.addAll(listOf("idem-checkout-1", "idem-checkout-2"))
        }
        var attemptCount = 0
        val capturedKeys = mutableListOf<String>()
        val capturedBodies = mutableListOf<String>()
        val capturedTokens = mutableListOf<String?>()

        api.checkoutHandler = { _, idempotencyKey, turnstileToken, body ->
            val buffer = Buffer()
            body.writeTo(buffer)
            val bodyString = buffer.readUtf8()
            capturedKeys.add(idempotencyKey)
            capturedBodies.add(bodyString)
            capturedTokens.add(turnstileToken)
            assertTrue(store.records.containsKey(idempotencyKey))

            attemptCount += 1
            when (attemptCount) {
                1 -> throw SocketTimeoutException("timeout")
                2 -> Response.error(
                    403,
                    """{"error":"BOT_CHALLENGE_REQUIRED","challengeUrl":"/api/v1/edge/turnstile/challenge"}"""
                        .toResponseBody("application/json".toMediaType()),
                )

                else -> Response.success(201, sampleOrderDto(status = "PROCESSING_FULFILLMENT"))
            }
        }

        val repository = CheckoutRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(initialSession = buyerSession),
            pendingTransactionStore = store,
            errorClassifier = classifier,
            requestIdGenerator = idGenerator,
            json = json,
        )

        val firstOutcome = repository.placeOrder(sampleInput) as Err
        assertEquals(TimeoutFailure, firstOutcome.failure)
        assertEquals(PendingTransactionState.UNKNOWN_OUTCOME, store.records["idem-checkout-1"]!!.state)

        val secondBlocked = repository.placeOrder(sampleInput) as Err
        assertEquals(ConflictFailure("CHECKOUT_ATTEMPT_PENDING"), secondBlocked.failure)
        assertEquals(1, attemptCount)

        val retryBlockedByEdge = repository.retryUnfinishedCheckout(IdempotencyKey("idem-checkout-1")) as Err
        assertTrue(retryBlockedByEdge.failure is ForbiddenFailure)
        assertEquals(PendingTransactionState.UNKNOWN_OUTCOME, store.records["idem-checkout-1"]!!.state)

        val retrySucceeded = repository.retryUnfinishedCheckout(
            idempotencyKey = IdempotencyKey("idem-checkout-1"),
            turnstileToken = "cf-token-123",
        ) as Ok
        assertEquals(OrderStatus.PROCESSING_FULFILLMENT, retrySucceeded.value.status)
        assertEquals(BigDecimal("193800"), retrySucceeded.value.finalTotal)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["idem-checkout-1"]!!.state)
        assertEquals("ORD-20261022-7F3A9C1B", store.records["idem-checkout-1"]!!.referenceNumber)

        assertEquals(listOf("idem-checkout-1", "idem-checkout-1", "idem-checkout-1"), capturedKeys)
        assertEquals(capturedBodies[0], capturedBodies[1])
        assertEquals(capturedBodies[0], capturedBodies[2])
        assertEquals(listOf(null, null, "cf-token-123"), capturedTokens)
    }

    @Test
    fun updatesOrRemovesLedgerByDispositionAndValidatesClientBounds() = runTest {
        val api = FakeOrderApiService()
        val store = FakePendingTransactionStore()
        val idGenerator = FakeRequestIdGenerator().apply {
            queuedIds.addAll(listOf("k-1", "k-2", "k-3", "k-4"))
        }

        val repository = CheckoutRepositoryImpl(
            apiService = api,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(initialSession = buyerSession),
            pendingTransactionStore = store,
            errorClassifier = classifier,
            requestIdGenerator = idGenerator,
            json = json,
        )

        val invalidName = repository.placeOrder(sampleInput.copy(recipientName = " ")) as Err
        assertEquals(
            ClientValidationFailure(ClientValidationReason.CHECKOUT_RECIPIENT_NAME_REQUIRED),
            invalidName.failure,
        )

        api.checkoutHandler = { _, _, _, _ ->
            Response.error(
                429,
                """{"error":"WAITING_ROOM_QUEUED","position":4,"ahead":3,"totalQueued":12,"pollAfterSeconds":5}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val waitingOutcome = repository.placeOrder(sampleInput) as Err
        assertTrue(waitingOutcome.failure is CheckoutWaitingRoomFailure)
        assertNull(store.records["k-1"])

        api.checkoutHandler = { _, _, _, _ ->
            Response.error(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-RB-1","rolledBack":true,"reason":"escrow: short"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val rolledBack = repository.placeOrder(sampleInput) as Err
        assertTrue(rolledBack.failure is CheckoutRolledBackFailure)
        assertEquals(PendingTransactionState.CONCLUDED, store.records["k-2"]!!.state)
        assertEquals("ORD-RB-1", store.records["k-2"]!!.referenceNumber)

        api.checkoutHandler = { _, _, _, _ ->
            Response.error(
                409,
                """{"error":"CHECKOUT_IN_PROGRESS","orderNumber":"ORD-PROG-1"}"""
                    .toResponseBody("application/json".toMediaType()),
            )
        }
        val inProgress = repository.placeOrder(sampleInput) as Err
        assertEquals(UnknownOutcomeFailure("CHECKOUT_IN_PROGRESS"), inProgress.failure)
        assertEquals(PendingTransactionState.UNKNOWN_OUTCOME, store.records["k-3"]!!.state)
        assertEquals("ORD-PROG-1", store.records["k-3"]!!.referenceNumber)

        val unfinished = (repository.getUnfinishedCheckout() as Ok).value!!
        assertEquals(IdempotencyKey("k-3"), unfinished.idempotencyKey)
        assertEquals(OrderNumber("ORD-PROG-1"), unfinished.orderNumber)

        val discarded = repository.discardUnfinishedCheckout(IdempotencyKey("k-3"))
        assertTrue(discarded is Ok)
        assertNull((repository.getUnfinishedCheckout() as Ok).value)

        api.getOrderHandler = { _, orderId ->
            assertEquals("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f", orderId)
            Response.success(200, sampleOrderDto())
        }
        val fetched = repository.getOrder(OrderId("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f")) as Ok
        assertEquals(OrderNumber("ORD-20261022-7F3A9C1B"), fetched.value.orderNumber)

        api.getWaitingRoomStatusHandler = {
            Response.success(
                200,
                WaitingRoomStatusDto(
                    active = true,
                    admitted = true,
                    position = null,
                    ahead = null,
                    totalQueued = 10,
                    pollAfterSeconds = 5,
                    expiresInSeconds = 120,
                ),
            )
        }
        val wrStatus = repository.pollWaitingRoom() as Ok
        assertTrue(wrStatus.value.admitted)
        assertEquals(120, wrStatus.value.expiresInSeconds)
    }
}
