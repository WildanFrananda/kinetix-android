package com.kinetix.shop.viewmodels.checkout

import com.kinetix.shop.core.config.TurnstileConfig
import com.kinetix.shop.core.failure.CheckoutTierRefusedFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeCartRepository
import com.kinetix.shop.fakes.FakeCheckoutRepository
import com.kinetix.shop.fakes.FakeFeatureFlagProvider
import com.kinetix.shop.fakes.FakeProfileRepository
import com.kinetix.shop.fakes.FakeWalletRepository
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.cart.CartItem
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.ShippingTierQuote
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.VoucherCode
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.state.checkout.CheckoutCompletedUiState
import com.kinetix.shop.state.checkout.CheckoutReadyUiState
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private val sampleCart = Cart(
        customerPrincipalId = PrincipalId("buyer-1"),
        items = persistentListOf(
            CartItem(
                productId = ProductSku("KOPI-ARABIKA-250"),
                productTitle = "Kopi Arabika Gayo 250 g",
                unitPrice = BigDecimal("85000"),
                quantity = 2,
                categoryId = "kopi",
                merchantPrincipalId = PrincipalId("merchant-1"),
                lineTotal = BigDecimal("170000"),
            )
        ),
        appliedVoucherCode = VoucherCode("HEMAT10"),
        subtotal = BigDecimal("170000"),
        updatedAt = "2026-10-22T03:15:07Z",
    )

    private val remainingCartAfterOrder = Cart(
        customerPrincipalId = PrincipalId("buyer-1"),
        items = persistentListOf(
            CartItem(
                productId = ProductSku("TEH-MELATI-100"),
                productTitle = "Teh Melati 100 g",
                unitPrice = BigDecimal("25000"),
                quantity = 1,
                categoryId = "teh",
                merchantPrincipalId = PrincipalId("merchant-1"),
                lineTotal = BigDecimal("25000"),
            )
        ),
        appliedVoucherCode = null,
        subtotal = BigDecimal("25000"),
        updatedAt = "2026-10-22T03:16:00Z",
    )

    private val sampleOrder = PlacedOrder(
        id = OrderId("0b6d3c2e-8f1a-4c5d-9e2b-1a2b3c4d5e6f"),
        orderNumber = OrderNumber("ORD-20261022-7F3A9C1B"),
        customerPrincipalId = PrincipalId("buyer-1"),
        merchantPrincipalId = PrincipalId("merchant-1"),
        driverPrincipalId = null,
        status = OrderStatus.PAID,
        subtotal = BigDecimal("170000"),
        discountAmount = BigDecimal("17000"),
        appliedVoucher = "HEMAT10",
        finalTotal = BigDecimal("165000"),
        shippingAddress = "Jl. Contoh Raya No. 12, Jakarta Pusat 10310",
        shippingServiceTier = "KINETIX_REGULAR",
        baseShippingFee = BigDecimal("12000"),
        shippingDiscount = BigDecimal.ZERO,
        finalShippingFee = BigDecimal("12000"),
        distanceKm = 7.42,
        shippingQuoteBasis = "DISTANCE_QUOTED",
        createdAt = "2026-10-22T03:15:07Z",
        items = persistentListOf(
            OrderItem(
                id = "item-1",
                productId = ProductSku("KOPI-ARABIKA-250"),
                productTitle = "Kopi Arabika Gayo 250 g",
                unitPrice = BigDecimal("85000"),
                quantity = 2,
                lineSubtotal = BigDecimal("170000"),
            )
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun prefillsConfirmedProfileOnlyReReadsCartAfter201AndNeverClearsCart() = runTest(testDispatcher) {
        val cartRepo = FakeCartRepository()
        var cartReadCount = 0
        var clearCartCalled = false
        cartRepo.getCartHandler = {
            cartReadCount += 1
            if (cartReadCount == 1) Ok(sampleCart) else Ok(remainingCartAfterOrder)
        }
        cartRepo.clearCartHandler = {
            clearCartCalled = true
            Ok(com.kinetix.shop.core.result.UnitSentinel)
        }

        val profileRepo = FakeProfileRepository()
        profileRepo.getProfileResult = Err(NotFoundFailure("PROFILE_NOT_FOUND"))
        profileRepo.cachedProfile = DeliveryProfile(
            id = 7L,
            accountId = AccountId(1L),
            fullName = "Unconfirmed Draft",
            phoneNumber = "081200000000",
            streetAddress = "Jl. Draft",
            city = "Jakarta",
            postalCode = "10110",
            avatarUrl = null,
            latitude = null,
            longitude = null,
            geocodedAt = null,
            isConfirmed = false,
        )

        val checkoutRepo = FakeCheckoutRepository()
        checkoutRepo.placeOrderHandler = { _, _ -> Ok(sampleOrder) }

        val viewModel = CheckoutViewModel(
            cartRepository = cartRepo,
            profileRepository = profileRepo,
            walletRepository = FakeWalletRepository(),
            checkoutRepository = checkoutRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()

        val ready = viewModel.uiState.value as CheckoutReadyUiState
        assertNull(ready.confirmedProfile)
        assertTrue(ready.isCheckoutEnabled)

        viewModel.placeOrder(
            shippingAddress = "Jl. Contoh Raya No. 12, Jakarta Pusat 10310",
            recipientName = "Siti Rahmawati",
            recipientPhone = "081200001234",
            shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
            voucherCode = null,
        )
        advanceUntilIdle()

        val completed = viewModel.uiState.value as CheckoutCompletedUiState
        assertEquals(sampleOrder.orderNumber, completed.order.orderNumber)
        assertEquals(1, completed.remainingCart?.items?.size)
        assertFalse(completed.cartRefreshFailed)
        assertEquals(2, cartReadCount)
        assertFalse(clearCartCalled)
    }

    @Test
    fun blocksNewAttemptWhenUnfinishedExistsNeverAutoReplaysAndHonorsFlags() = runTest(testDispatcher) {
        val cartRepo = FakeCartRepository()
        cartRepo.getCartHandler = { Ok(sampleCart) }

        val unfinished = UnfinishedCheckoutAttempt(
            idempotencyKey = IdempotencyKey("idem-prev-1"),
            shippingAddress = "Jl. Contoh Raya No. 12",
            recipientName = "Siti Rahmawati",
            recipientPhone = "081200001234",
            shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
            voucherCode = null,
            orderNumber = OrderNumber("ORD-PREV-1"),
            state = PendingTransactionState.UNKNOWN_OUTCOME,
            createdAtEpochSeconds = 1_700_000_000L,
            updatedAtEpochSeconds = 1_700_000_010L,
        )
        val checkoutRepo = FakeCheckoutRepository()
        var activeAttempt: UnfinishedCheckoutAttempt? = unfinished
        checkoutRepo.getUnfinishedHandler = { Ok(activeAttempt) }
        checkoutRepo.retryUnfinishedHandler = { _, _ ->
            activeAttempt = null
            Ok(sampleOrder)
        }

        val flags = FakeFeatureFlagProvider(
            checkoutEnabled = true,
            walletTopUpEnabled = false,
        )

        val viewModel = CheckoutViewModel(
            cartRepository = cartRepo,
            profileRepository = FakeProfileRepository(),
            walletRepository = FakeWalletRepository(),
            checkoutRepository = checkoutRepo,
            featureFlagProvider = flags,
        )
        advanceUntilIdle()

        assertTrue(checkoutRepo.retryCalls.isEmpty())
        val ready = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals(unfinished, ready.unfinishedAttempt)
        assertFalse(ready.isWalletTopUpEnabled)

        viewModel.placeOrder(
            shippingAddress = "Jl. Baru",
            recipientName = "Siti",
            recipientPhone = "081200001234",
            shippingServiceTier = null,
            voucherCode = null,
        )
        advanceUntilIdle()
        assertTrue(checkoutRepo.placeOrderCalls.isEmpty())
        assertEquals(
            ConflictFailure("CHECKOUT_ATTEMPT_PENDING"),
            (viewModel.uiState.value as CheckoutReadyUiState).actionFailure,
        )

        viewModel.retryUnfinishedCheckout()
        advanceUntilIdle()
        assertEquals(1, checkoutRepo.retryCalls.size)
        assertEquals(IdempotencyKey("idem-prev-1"), checkoutRepo.retryCalls.single().first)
        assertTrue(viewModel.uiState.value is CheckoutCompletedUiState)
    }

    @Test
    fun handlesTurnstileChallengeWaitingRoomLifecyclePollingAndTierHighlights() = runTest(testDispatcher) {
        val cartRepo = FakeCartRepository()
        cartRepo.getCartHandler = { Ok(sampleCart) }

        val checkoutRepo = FakeCheckoutRepository()
        var callIndex = 0
        checkoutRepo.placeOrderHandler = { _, token ->
            callIndex += 1
            when (callIndex) {
                1 -> Err(
                    CheckoutTierRefusedFailure(
                        code = "SHIPPING_TIER_NOT_ESTABLISHED",
                        requestedTier = "KINETIX_INSTANT",
                        availableTiers = persistentListOf("KINETIX_SAMEDAY", "KINETIX_REGULAR"),
                    )
                )

                2 -> Err(
                    CheckoutWaitingRoomFailure(
                        position = 5,
                        ahead = 4,
                        totalQueued = 20,
                        pollAfterSeconds = 2,
                    )
                )

                3 -> Err(
                    ForbiddenFailure(
                        code = "BOT_CHALLENGE_REQUIRED",
                        challengeUrl = "/api/v1/edge/turnstile/challenge",
                    )
                )

                else -> {
                    assertEquals("cf-pass-token", token)
                    Ok(sampleOrder)
                }
            }
        }
        checkoutRepo.pollWaitingRoomHandler = {
            Ok(
                WaitingRoomStatus(
                    active = true,
                    admitted = true,
                    position = null,
                    ahead = null,
                    totalQueued = 20,
                    pollAfterSeconds = 2,
                    expiresInSeconds = 120,
                )
            )
        }

        val viewModel = CheckoutViewModel(
            cartRepository = cartRepo,
            profileRepository = FakeProfileRepository(),
            walletRepository = FakeWalletRepository(),
            checkoutRepository = checkoutRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
            turnstileConfig = TurnstileConfig("https://api.kinetix.invalid"),
        )
        advanceUntilIdle()

        viewModel.placeOrder(
            shippingAddress = "Jl. Contoh Raya No. 12",
            recipientName = "Siti Rahmawati",
            recipientPhone = "081200001234",
            shippingServiceTier = ShippingServiceTier.KINETIX_INSTANT,
            voucherCode = null,
        )
        advanceUntilIdle()
        val afterTierRefused = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals(
            listOf(ShippingServiceTier.KINETIX_SAMEDAY, ShippingServiceTier.KINETIX_REGULAR),
            afterTierRefused.availableTiersOverride,
        )

        viewModel.placeOrder(
            shippingAddress = "Jl. Contoh Raya No. 12",
            recipientName = "Siti Rahmawati",
            recipientPhone = "081200001234",
            shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
            voucherCode = null,
        )
        advanceUntilIdle()
        val queuedWhileStopped = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals(5, queuedWhileStopped.waitingRoomStatus?.position)
        advanceTimeBy(5_000L.milliseconds)
        runCurrent()
        assertEquals(0, checkoutRepo.waitingRoomPollCount)

        viewModel.onScreenStarted()
        advanceTimeBy(2_500L.milliseconds)
        runCurrent()
        assertEquals(1, checkoutRepo.waitingRoomPollCount)
        assertNull((viewModel.uiState.value as CheckoutReadyUiState).waitingRoomStatus)

        viewModel.placeOrder(
            shippingAddress = "Jl. Contoh Raya No. 12",
            recipientName = "Siti Rahmawati",
            recipientPhone = "081200001234",
            shippingServiceTier = ShippingServiceTier.KINETIX_REGULAR,
            voucherCode = null,
        )
        advanceUntilIdle()
        val challenged = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals(
            "https://api.kinetix.invalid/api/v1/edge/turnstile/challenge",
            challenged.botChallengeUrl,
        )

        viewModel.submitBotChallengeToken("cf-pass-token")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is CheckoutCompletedUiState)

        viewModel.onScreenStopped()
    }

    @Test
    fun quotesLiveShippingAndTotalFromHoistedFormAndEvaluatesWalletSufficiency() = runTest(testDispatcher) {
        val sampleCart = Cart(
            customerPrincipalId = PrincipalId("buyer-1"),
            items = persistentListOf(
                CartItem(
                    productId = ProductSku("SKU-1"),
                    productTitle = "Kopi Arabika",
                    unitPrice = BigDecimal("100000"),
                    quantity = 2,
                    categoryId = "kopi",
                    merchantPrincipalId = PrincipalId("merch-1"),
                    lineTotal = BigDecimal("200000"),
                )
            ),
            appliedVoucherCode = VoucherCode("HEMAT20"),
            subtotal = BigDecimal("200000"),
            updatedAt = "2026-12-28T00:00:00Z",
        )
        val cartRepo = FakeCartRepository().apply {
            getCartHandler = { Ok(sampleCart) }
        }
        val profileRepo = FakeProfileRepository().apply {
            getProfileResult = Ok(
                DeliveryProfile(
                    id = 1L,
                    accountId = AccountId(1L),
                    fullName = "Wildan",
                    phoneNumber = "08123456789",
                    streetAddress = "Jl. Sudirman No. 10",
                    city = "Jakarta",
                    postalCode = "10220",
                    avatarUrl = null,
                    latitude = -6.2,
                    longitude = 106.8,
                    geocodedAt = "2026-12-28T00:00:00Z",
                    isConfirmed = true,
                )
            )
        }
        val checkoutRepo = FakeCheckoutRepository().apply {
            quoteCheckoutHandler = { _, tier, _ ->
                val resolvedTier = tier ?: ShippingServiceTier.KINETIX_REGULAR
                val fee = if (resolvedTier == ShippingServiceTier.KINETIX_INSTANT) {
                    BigDecimal("400000")
                } else {
                    BigDecimal("12000")
                }
                val finalTotal = BigDecimal("180000") + fee
                Ok(
                    CheckoutQuote(
                        merchantPrincipalId = PrincipalId("merch-1"),
                        merchantStoreName = "Kopi Nusantara",
                        subtotal = BigDecimal("200000"),
                        discountAmount = BigDecimal("20000"),
                        appliedVoucher = VoucherCode("HEMAT20"),
                        selectedServiceTier = resolvedTier,
                        baseShippingFee = fee,
                        shippingDiscount = BigDecimal.ZERO,
                        finalShippingFee = fee,
                        finalTotal = finalTotal,
                        distanceKm = 5.0,
                        parcelWeightGrams = 1000,
                        tiers = persistentListOf(
                            ShippingTierQuote(
                                serviceTier = ShippingServiceTier.KINETIX_REGULAR,
                                serviceName = "Regular",
                                estimatedDeliveryTime = "1 - 3 Hari",
                                distanceKm = 5.0,
                                isAvailable = true,
                                unavailableReason = null,
                                baseShippingFee = BigDecimal("12000"),
                                estimatedFinalTotal = BigDecimal("192000"),
                            ),
                        ),
                    )
                )
            }
        }
        val viewModel = CheckoutViewModel(
            cartRepository = cartRepo,
            profileRepository = profileRepo,
            walletRepository = FakeWalletRepository(),
            checkoutRepository = checkoutRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()

        val initialReady = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals("Wildan", initialReady.recipientNameInput)
        assertEquals(BigDecimal("192000"), initialReady.quote?.finalTotal)
        assertEquals(true, initialReady.isWalletSufficientForQuote)
        assertNull(initialReady.walletShortfallRupiah)

        viewModel.onShippingTierSelected(ShippingServiceTier.KINETIX_INSTANT)
        advanceUntilIdle()

        val afterInstant = viewModel.uiState.value as CheckoutReadyUiState
        assertEquals(BigDecimal("580000"), afterInstant.quote?.finalTotal)
        assertEquals(false, afterInstant.isWalletSufficientForQuote)
        assertEquals(80_000L, afterInstant.walletShortfallRupiah)
    }
}
