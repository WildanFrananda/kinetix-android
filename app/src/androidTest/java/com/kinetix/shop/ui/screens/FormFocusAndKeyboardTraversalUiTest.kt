package com.kinetix.shop.ui.screens

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.auth.SignInAuthenticated
import com.kinetix.shop.models.auth.SignInOutcome
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.cart.CartItem
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.ids.VoucherCode
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.profile.ProfileUpdateOutcome
import com.kinetix.shop.models.profile.UpdateDeliveryProfileInput
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpHistoryPage
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.repositories.auth.AuthRepository
import com.kinetix.shop.repositories.cart.CartRepository
import com.kinetix.shop.repositories.checkout.CheckoutRepository
import com.kinetix.shop.repositories.profile.ProfileRepository
import com.kinetix.shop.repositories.wallet.WalletRepository
import com.kinetix.shop.services.auth.MfaChallengeStore
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.state.common.FormAuthenticatedUiState
import com.kinetix.shop.ui.screens.auth.SignInScreen
import com.kinetix.shop.ui.screens.checkout.CheckoutScreen
import com.kinetix.shop.ui.screens.wallet.WalletScreen
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.viewmodels.auth.SignInViewModel
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel
import com.kinetix.shop.viewmodels.wallet.WalletViewModel
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FormFocusAndKeyboardTraversalUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun signInScreenImeNextMovesFocusToPasswordAndImeDoneSubmits() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val authRepo = RecordingAuthRepository()
        val viewModel = SignInViewModel(
            authRepository = authRepo,
            mfaChallengeStore = NoOpMfaChallengeStore(),
        )

        composeRule.setContent {
            KinetixTheme {
                SignInScreen(
                    viewModel = viewModel,
                    onNavigateToRegister = {},
                )
            }
        }

        val emailLabel = context.getString(R.string.field_email)
        val passwordLabel = context.getString(R.string.field_password)

        composeRule.onNodeWithText(emailLabel).performClick()
        composeRule.onNodeWithText(emailLabel).assertIsFocused()
        composeRule.onNodeWithText(emailLabel).performTextInput("buyer@kinetix.shop")
        composeRule.onNodeWithText(emailLabel).performImeAction()

        composeRule.onNodeWithText(passwordLabel).assertIsFocused()
        composeRule.onNodeWithText(passwordLabel).performTextInput("KinetixPass123!")
        composeRule.onNodeWithText(passwordLabel).performImeAction()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            viewModel.uiState.value is FormAuthenticatedUiState
        }
        assertEquals("buyer@kinetix.shop", authRepo.lastEmail)
        assertEquals("KinetixPass123!", authRepo.lastPassword)
        assertTrue(viewModel.uiState.value is FormAuthenticatedUiState)
    }

    @Test
    fun checkoutScreenImeNextTraversesDeliveryFieldsAndImeDoneClearsFocus() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewModel = CheckoutViewModel(
            cartRepository = SingleItemCartRepository(),
            profileRepository = EmptyProfileRepository(),
            walletRepository = RecordingWalletRepository(),
            checkoutRepository = MinimalCheckoutRepository(),
            featureFlagProvider = EnabledFlags(),
        )

        composeRule.setContent {
            KinetixTheme {
                CheckoutScreen(
                    viewModel = viewModel,
                    onNavigateToWallet = {},
                    onViewOrder = {},
                    onBackToCart = {},
                    onContinueShopping = {},
                )
            }
        }

        val nameLabel = context.getString(R.string.checkout_recipient_name_label)
        val phoneLabel = context.getString(R.string.checkout_recipient_phone_label)
        val addressLabel = context.getString(R.string.checkout_shipping_address_label)

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(nameLabel).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(nameLabel).performScrollTo().performClick()
        composeRule.onNodeWithText(nameLabel).assertIsFocused()
        composeRule.onNodeWithText(nameLabel).performTextInput("Siti")
        composeRule.onNodeWithText(nameLabel).performImeAction()

        composeRule.onNodeWithText(phoneLabel).assertIsFocused()
        composeRule.onNodeWithText(phoneLabel).performTextInput("08123456789")
        composeRule.onNodeWithText(phoneLabel).performImeAction()

        composeRule.onNodeWithText(addressLabel).assertIsFocused()
        composeRule.onNodeWithText(addressLabel).performTextInput("Jl. Merdeka No. 9")
        composeRule.onNodeWithText(addressLabel).performImeAction()

        composeRule.onNodeWithText(addressLabel).assertIsNotFocused()
    }

    @Test
    fun walletScreenImeDoneOnAmountFieldSubmitsHoistedTopUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val walletRepo = RecordingWalletRepository()
        val viewModel = WalletViewModel(
            walletRepository = walletRepo,
            featureFlagProvider = EnabledFlags(),
            savedStateHandle = SavedStateHandle(),
        )

        composeRule.setContent {
            KinetixTheme {
                WalletScreen(viewModel = viewModel)
            }
        }

        val amountLabel = context.getString(R.string.wallet_amount_field_label)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(amountLabel).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText(amountLabel).performClick()
        composeRule.onNodeWithText(amountLabel).assertIsFocused()
        composeRule.onNodeWithText(amountLabel).performTextInput("150000")
        composeRule.onNodeWithText(amountLabel).performImeAction()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            walletRepo.submittedInputs.isNotEmpty()
        }
        val submitted = walletRepo.submittedInputs.single()
        assertEquals(150_000L, submitted.amountRupiah)
        assertEquals(TopUpPaymentMethod.MIDTRANS_VA, submitted.paymentMethod)
        assertEquals(VirtualAccountBank.BCA, submitted.bank)
    }

    private class RecordingAuthRepository : AuthRepository {
        var lastEmail: String? = null
            private set
        var lastPassword: String? = null
            private set

        override suspend fun register(
            email: String,
            password: String,
            turnstileToken: String?,
        ): Result<StoredSession> = error("Unused")

        override suspend fun signIn(
            email: String,
            password: String,
            turnstileToken: String?,
        ): Result<SignInOutcome> {
            lastEmail = email
            lastPassword = password
            return Ok(
                SignInAuthenticated(
                    StoredSession(
                        accessToken = "acc-1",
                        refreshToken = "ref-1",
                        expiresAtEpochSeconds = 1_800_000_000L,
                        accountId = AccountId(1L),
                        principalId = PrincipalId("buyer-1"),
                        email = email,
                        role = "customer",
                    )
                )
            )
        }

        override suspend fun verifyTwoFactor(
            challengeToken: String,
            code: String,
        ): Result<StoredSession> = error("Unused")
    }

    private class NoOpMfaChallengeStore : MfaChallengeStore {
        override fun store(challengeToken: String) = Unit
        override fun peek(): String? = null
        override fun clear() = Unit
    }

    private class SingleItemCartRepository : CartRepository {
        private val cart = Cart(
            customerPrincipalId = PrincipalId("buyer-1"),
            items = persistentListOf(
                CartItem(
                    productId = ProductSku("SKU-FOCUS-1"),
                    productTitle = "Focus Lamp",
                    unitPrice = BigDecimal("100000"),
                    quantity = 1,
                    categoryId = "home",
                    merchantPrincipalId = PrincipalId("merch-1"),
                    lineTotal = BigDecimal("100000"),
                )
            ),
            appliedVoucherCode = null,
            subtotal = BigDecimal("100000"),
            updatedAt = "2026-12-28T00:00:00Z",
        )

        override suspend fun getCart(): Result<Cart> = Ok(cart)
        override suspend fun addCartItem(sku: ProductSku, quantity: Int): Result<Cart> = Ok(cart)
        override suspend fun updateCartItem(sku: ProductSku, quantity: Int): Result<Cart> = Ok(cart)
        override suspend fun removeCartItem(sku: ProductSku): Result<Cart> = Ok(cart)
        override suspend fun applyCartVoucher(code: VoucherCode): Result<Cart> = Ok(cart)
        override suspend fun removeCartVoucher(): Result<Cart> = Ok(cart)
        override suspend fun clearCart(): Result<UnitSentinel> = Ok(UnitSentinel)
    }

    private class EmptyProfileRepository : ProfileRepository {
        override suspend fun getCachedProfile(): DeliveryProfile? = null
        override suspend fun getProfile(): Result<DeliveryProfile> = Ok(
            DeliveryProfile(
                id = 1L,
                accountId = AccountId(1L),
                fullName = "",
                phoneNumber = "",
                streetAddress = "",
                city = "",
                postalCode = "",
                avatarUrl = null,
                latitude = null,
                longitude = null,
                geocodedAt = null,
                isConfirmed = false,
            )
        )

        override suspend fun updateProfile(input: UpdateDeliveryProfileInput): Result<ProfileUpdateOutcome> =
            error("Unused")
    }

    private class MinimalCheckoutRepository : CheckoutRepository {
        override suspend fun getUnfinishedCheckout(): Result<UnfinishedCheckoutAttempt?> = Ok(null)
        override suspend fun quoteCheckout(
            shippingAddress: String,
            shippingServiceTier: ShippingServiceTier?,
            voucherCode: String?,
        ): Result<CheckoutQuote> {
            return Ok(
                CheckoutQuote(
                    merchantPrincipalId = PrincipalId("merch-1"),
                    merchantStoreName = "Home Store",
                    subtotal = BigDecimal("100000"),
                    discountAmount = BigDecimal.ZERO,
                    appliedVoucher = null,
                    selectedServiceTier = ShippingServiceTier.KINETIX_REGULAR,
                    baseShippingFee = BigDecimal("10000"),
                    shippingDiscount = BigDecimal.ZERO,
                    finalShippingFee = BigDecimal("10000"),
                    finalTotal = BigDecimal("110000"),
                    distanceKm = 2.0,
                    parcelWeightGrams = 500,
                    tiers = persistentListOf(),
                )
            )
        }

        override suspend fun placeOrder(input: CheckoutInput, turnstileToken: String?): Result<PlacedOrder> =
            error("Unused")

        override suspend fun retryUnfinishedCheckout(
            idempotencyKey: IdempotencyKey,
            turnstileToken: String?,
        ): Result<PlacedOrder> = error("Unused")

        override suspend fun discardUnfinishedCheckout(idempotencyKey: IdempotencyKey): Result<UnitSentinel> =
            Ok(UnitSentinel)

        override suspend fun getOrder(orderId: OrderId): Result<PlacedOrder> = error("Unused")
        override suspend fun pollWaitingRoom(): Result<WaitingRoomStatus> = error("Unused")
    }

    private class RecordingWalletRepository : WalletRepository {
        val submittedInputs: MutableList<CreateTopUpInput> = mutableListOf()

        override suspend fun getWalletBalance(): Result<CustomerWallet> {
            return Ok(
                CustomerWallet(
                    id = 1L,
                    ownerPrincipalId = PrincipalId("buyer-1"),
                    exists = true,
                    availableBalance = BigDecimal("250000"),
                    heldOrPendingBalance = BigDecimal.ZERO,
                    currency = "IDR",
                )
            )
        }

        override suspend fun getTopUpPolicy(): Result<TopUpPolicy> {
            return Ok(
                TopUpPolicy(
                    currency = "IDR",
                    maximumAmount = BigDecimal("2000000"),
                    maximumWalletBalance = BigDecimal("2000000"),
                    maximumPendingCount = 1,
                    activePendingCount = 0L,
                    activePendingReferenceNumber = null,
                    methods = persistentMapOf(
                        TopUpPaymentMethod.MIDTRANS_VA to TopUpMethodPolicy(
                            method = TopUpPaymentMethod.MIDTRANS_VA,
                            minimumAmount = BigDecimal("20000"),
                            adminFeeType = TopUpAdminFeeType.FLAT,
                            adminFeeAmount = BigDecimal("4500"),
                            adminFeeBps = 0,
                            expiryMinutes = 120,
                            supportedBanks = persistentListOf(
                                VirtualAccountBank.BCA,
                                VirtualAccountBank.BNI,
                            ),
                        ),
                    ),
                )
            )
        }

        override suspend fun listTrackedTopUps(): Result<List<TrackedTopUpItem>> = Ok(emptyList())
        override suspend fun listTopUpHistory(
            page: Int,
            pageSize: Int,
            status: TopUpStatus?,
        ): Result<TopUpHistoryPage> {
            return Ok(
                TopUpHistoryPage(
                    items = persistentListOf(),
                    page = page,
                    pageSize = pageSize,
                    totalCount = 0L,
                )
            )
        }

        override suspend fun startTopUp(input: CreateTopUpInput): Result<TopUpRecord> {
            submittedInputs.add(input)
            return Ok(
                TopUpRecord(
                    referenceNumber = TopUpReference("TOPUP-IME-1"),
                    status = TopUpStatus.PENDING,
                    amount = BigDecimal.valueOf(input.amountRupiah),
                    adminFee = BigDecimal("4500"),
                    totalAmount = BigDecimal.valueOf(input.amountRupiah + 4500L),
                    paymentMethod = input.paymentMethod,
                    instructions = null,
                )
            )
        }

        override suspend fun retryPendingTopUp(idempotencyKey: IdempotencyKey): Result<TopUpRecord> = error("Unused")
        override suspend fun dismissPendingTopUp(idempotencyKey: IdempotencyKey): Result<UnitSentinel> =
            Ok(UnitSentinel)

        override suspend fun refreshTopUpStatus(
            referenceNumber: TopUpReference,
            idempotencyKey: IdempotencyKey?,
        ): Result<TopUpRecord> = error("Unused")

        override suspend fun cancelTopUp(
            referenceNumber: TopUpReference,
            idempotencyKey: IdempotencyKey?,
        ): Result<TopUpRecord> = error("Unused")
    }

    private class EnabledFlags : FeatureFlagProvider {
        override fun isForceUpdateRequired(currentVersionCode: Int): Boolean = false
        override fun isCheckoutEnabled(): Boolean = true
        override fun isWalletTopUpEnabled(): Boolean = true
        override fun isLiveTrackingEnabled(): Boolean = true
        override fun isOutboxSyncEnabled(): Boolean = true
        override suspend fun refreshFlags(): Boolean = true
    }
}
