package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kinetix.shop.R
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.format.LocaleFormatter
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.cart.CartItem
import com.kinetix.shop.models.catalog.Category
import com.kinetix.shop.models.catalog.ProductDetail
import com.kinetix.shop.models.catalog.ProductPage
import com.kinetix.shop.models.catalog.ProductSummary
import com.kinetix.shop.models.catalog.StockStatus
import com.kinetix.shop.models.catalog.WarehouseStockInfo
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.OrderItem
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.ShippingTierQuote
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.CategorySlug
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.OrderNumber
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.ids.VoucherCode
import com.kinetix.shop.models.order.OrderPage
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import com.kinetix.shop.models.pricing.FlashSale
import com.kinetix.shop.models.pricing.ProductPriceIndication
import com.kinetix.shop.models.pricing.PromotionDiscount
import com.kinetix.shop.models.pricing.VoucherTerms
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.profile.ProfileUpdateOutcome
import com.kinetix.shop.models.profile.UpdateDeliveryProfileInput
import com.kinetix.shop.models.review.CreateDriverRatingInput
import com.kinetix.shop.models.review.CreateProductReviewInput
import com.kinetix.shop.models.review.ReviewPage
import com.kinetix.shop.models.review.ReviewSubmissionOutcome
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpHistoryPage
import com.kinetix.shop.models.wallet.TopUpInstructions
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.repositories.cart.CartRepository
import com.kinetix.shop.repositories.catalog.CatalogRepository
import com.kinetix.shop.repositories.checkout.CheckoutRepository
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.repositories.pricing.PricingRepository
import com.kinetix.shop.repositories.profile.ProfileRepository
import com.kinetix.shop.repositories.review.ReviewRepository
import com.kinetix.shop.repositories.wallet.WalletRepository
import com.kinetix.shop.routes.CartRoute
import com.kinetix.shop.routes.CheckoutRoute
import com.kinetix.shop.routes.HomeRoute
import com.kinetix.shop.routes.OrderDetailRoute
import com.kinetix.shop.routes.ProductDetailRoute
import com.kinetix.shop.routes.WalletRoute
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.ui.components.ThousandsSeparatorVisualTransformation
import com.kinetix.shop.ui.screens.cart.CartScreen
import com.kinetix.shop.ui.screens.catalog.HomeScreen
import com.kinetix.shop.ui.screens.catalog.ProductDetailScreen
import com.kinetix.shop.ui.screens.checkout.CheckoutScreen
import com.kinetix.shop.ui.screens.order.OrderDetailScreen
import com.kinetix.shop.ui.screens.wallet.WalletScreen
import com.kinetix.shop.ui.theme.KinetixTheme
import com.kinetix.shop.viewmodels.cart.CartViewModel
import com.kinetix.shop.viewmodels.catalog.HomeCatalogViewModel
import com.kinetix.shop.viewmodels.catalog.ProductDetailViewModel
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel
import com.kinetix.shop.viewmodels.order.OrderDetailViewModel
import com.kinetix.shop.viewmodels.wallet.WalletViewModel
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BuyerShoppingAndWalletPrefillJourneyUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeToProductDetailToCartToCheckoutShortfallPrefillsWalletAndSubmitsTopUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cartRepo = InMemoryCartRepository()
        val walletRepo = InMemoryWalletRepository(initialBalance = BigDecimal("100000"))
        val checkoutRepo = InMemoryCheckoutRepository(cartRepo = cartRepo)
        val flags = AllEnabledFeatureFlags()

        composeRule.setContent {
            KinetixTheme {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = backStackEntry?.destination
                val isOnHome = currentDestination?.hasRoute<HomeRoute>() == true
                val isOnCart = currentDestination?.hasRoute<CartRoute>() == true
                Scaffold(
                    bottomBar = {
                        AppRootNavigationChrome(
                            isRail = false,
                            isSignedIn = true,
                            isOnHome = isOnHome,
                            isOnSearch = false,
                            isOnCart = isOnCart,
                            isOnProfile = false,
                            onSelectHome = { navController.navigate(HomeRoute) { launchSingleTop = true } },
                            onSelectSearch = {},
                            onSelectCart = { navController.navigate(CartRoute) { launchSingleTop = true } },
                            onSelectProfile = {},
                        )
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                        ) {
                            composable<HomeRoute> { entry ->
                                val homeViewModel = remember(entry) {
                                    HomeCatalogViewModel(catalogRepository = StaticCatalogRepository())
                                }
                                HomeScreen(
                                    viewModel = homeViewModel,
                                    onSelectProduct = { sku ->
                                        navController.navigate(ProductDetailRoute(sku = sku.value))
                                    },
                                )
                            }
                            composable<ProductDetailRoute> { entry ->
                                val detailViewModel = remember(entry) {
                                    ProductDetailViewModel(
                                        catalogRepository = StaticCatalogRepository(),
                                        pricingRepository = StaticPricingRepository(),
                                        reviewRepository = EmptyReviewRepository(),
                                        cartRepository = cartRepo,
                                        savedStateHandle = entry.savedStateHandle,
                                    )
                                }
                                ProductDetailScreen(
                                    viewModel = detailViewModel,
                                    isSignedIn = true,
                                    onRequireSignIn = {},
                                )
                            }
                            composable<CartRoute> { entry ->
                                val cartViewModel = remember(entry) {
                                    CartViewModel(
                                        cartRepository = cartRepo,
                                        pricingRepository = StaticPricingRepository(),
                                    )
                                }
                                CartScreen(
                                    viewModel = cartViewModel,
                                    onProceedToCheckout = {
                                        navController.navigate(CheckoutRoute)
                                    },
                                )
                            }
                            composable<CheckoutRoute> { entry ->
                                val checkoutViewModel = remember(entry) {
                                    CheckoutViewModel(
                                        cartRepository = cartRepo,
                                        profileRepository = StaticProfileRepository(),
                                        walletRepository = walletRepo,
                                        checkoutRepository = checkoutRepo,
                                        featureFlagProvider = flags,
                                    )
                                }
                                CheckoutScreen(
                                    viewModel = checkoutViewModel,
                                    onNavigateToWallet = { prefill ->
                                        navController.navigate(
                                            WalletRoute(prefillAmountRupiah = prefill ?: 0L),
                                        )
                                    },
                                    onViewOrder = {},
                                    onBackToCart = { navController.popBackStack() },
                                    onContinueShopping = {},
                                )
                            }
                            composable<WalletRoute> { entry ->
                                val walletViewModel = remember(entry) {
                                    WalletViewModel(
                                        walletRepository = walletRepo,
                                        featureFlagProvider = flags,
                                        savedStateHandle = entry.savedStateHandle,
                                    )
                                }
                                WalletScreen(viewModel = walletViewModel)
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(SAMPLE_PRODUCT_TITLE).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(SAMPLE_PRODUCT_TITLE).performClick()

        val addToCartLabel = context.getString(R.string.product_detail_add_to_cart)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(addToCartLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(addToCartLabel).performScrollTo().performClick()

        val addedBanner = context.getString(R.string.product_detail_added_to_cart_banner)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(addedBanner).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, cartRepo.currentCart.items.size)

        composeRule.onNodeWithText(context.getString(R.string.nav_cart)).performClick()

        val proceedLabel = context.getString(R.string.cart_proceed_to_checkout)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(proceedLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(proceedLabel).performClick()

        val expectedInsufficient = context.getString(
            R.string.checkout_quote_wallet_insufficient_format,
            LocaleFormatter.formatMoney(BigDecimal("162000"), "IDR"),
        )
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(expectedInsufficient).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule
            .onNodeWithText(context.getString(R.string.checkout_wallet_topup_action))
            .performScrollTo()
            .performClick()

        val expectedTotalPreview = LocaleFormatter.formatMoney(BigDecimal("166500"), "IDR")
        val expectedPrefillDisplay = ThousandsSeparatorVisualTransformation()
            .filter(AnnotatedString("162000"))
            .text
            .text
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(expectedTotalPreview).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(expectedPrefillDisplay))
        composeRule.onNodeWithText(expectedPrefillDisplay).assertIsDisplayed()

        composeRule
            .onNodeWithText(context.getString(R.string.wallet_method_qris))
            .performClick()

        val submitLabel = context.getString(R.string.wallet_create_topup_idle)
        composeRule
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(submitLabel))
        composeRule.onNodeWithText(submitLabel).performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            walletRepo.submittedInputs.isNotEmpty()
        }
        val submitted = walletRepo.submittedInputs.single()
        assertEquals(162_000L, submitted.amountRupiah)
        assertEquals(TopUpPaymentMethod.MIDTRANS_QRIS, submitted.paymentMethod)
        assertNull(submitted.bank)
    }

    @Test
    fun checkoutPlacementNavigatesToOrderDetailWithPlacedOrderSummary() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cartRepo = InMemoryCartRepository().apply {
            seedItem()
        }
        val walletRepo = InMemoryWalletRepository(initialBalance = BigDecimal("500000"))
        val checkoutRepo = InMemoryCheckoutRepository(cartRepo = cartRepo)
        val orderRepo = InMemoryOrderRepository(checkoutRepo = checkoutRepo)
        val flags = AllEnabledFeatureFlags()

        composeRule.setContent {
            KinetixTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = CheckoutRoute,
                ) {
                    composable<CheckoutRoute> { entry ->
                        val checkoutViewModel = remember(entry) {
                            CheckoutViewModel(
                                cartRepository = cartRepo,
                                profileRepository = StaticProfileRepository(),
                                walletRepository = walletRepo,
                                checkoutRepository = checkoutRepo,
                                featureFlagProvider = flags,
                            )
                        }
                        CheckoutScreen(
                            viewModel = checkoutViewModel,
                            onNavigateToWallet = {},
                            onViewOrder = { orderId ->
                                navController.navigate(OrderDetailRoute(orderId = orderId.value))
                            },
                            onBackToCart = {},
                            onContinueShopping = {},
                        )
                    }
                    composable<OrderDetailRoute> { entry ->
                        val orderDetailViewModel = remember(entry) {
                            OrderDetailViewModel(
                                orderRepository = orderRepo,
                                savedStateHandle = entry.savedStateHandle,
                            )
                        }
                        OrderDetailScreen(
                            viewModel = orderDetailViewModel,
                            onTrackDelivery = {},
                            onReviewOrder = {},
                        )
                    }
                }
            }
        }

        val placeOrderLabel = context.getString(R.string.checkout_place_order_idle)
        val sufficientLabel = context.getString(R.string.checkout_quote_wallet_sufficient)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(sufficientLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(placeOrderLabel).performClick()

        val viewOrderLabel = context.getString(R.string.checkout_completed_view_order)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(viewOrderLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(viewOrderLabel).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText(PLACED_ORDER_NUMBER).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(PLACED_ORDER_NUMBER).assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.order_detail_track_delivery_action))
            .performScrollTo()
            .assertIsDisplayed()
    }

    private class StaticCatalogRepository : CatalogRepository {
        override suspend fun listCategories(): Result<List<Category>> {
            return Ok(
                listOf(
                    Category(
                        id = 1L,
                        name = "Coffee",
                        slug = CategorySlug("coffee"),
                    )
                )
            )
        }

        override suspend fun listProducts(
            categorySlug: CategorySlug?,
            query: String?,
            page: Int,
            pageSize: Int,
        ): Result<ProductPage> {
            return Ok(
                ProductPage(
                    totalCount = 1,
                    page = 1,
                    pageSize = 20,
                    items = persistentListOf(
                        ProductSummary(
                            id = 1L,
                            sku = ProductSku(SAMPLE_PRODUCT_SKU),
                            title = SAMPLE_PRODUCT_TITLE,
                            categoryName = "Coffee",
                            categorySlug = CategorySlug("coffee"),
                            price = "250000",
                            currency = "IDR",
                            imageUrl = "",
                            merchantPrincipalId = PrincipalId("merch-1"),
                            merchantStoreName = "Kopi Nusantara",
                            weightGrams = 250,
                            availableStock = 12,
                            stockStatus = StockStatus.IN_STOCK,
                        )
                    ),
                )
            )
        }

        override suspend fun getProductDetail(sku: ProductSku): Result<ProductDetail> {
            return Ok(
                ProductDetail(
                    id = 1L,
                    sku = sku,
                    title = SAMPLE_PRODUCT_TITLE,
                    description = "Single-origin Aceh highland beans.",
                    categoryName = "Coffee",
                    categorySlug = CategorySlug("coffee"),
                    price = "250000",
                    currency = "IDR",
                    imageUrl = "",
                    merchantPrincipalId = PrincipalId("merch-1"),
                    merchantStoreName = "Kopi Nusantara",
                    weightGrams = 250,
                    warehouseStock = WarehouseStockInfo(
                        sku = sku,
                        binLocation = "A-01",
                        availableQuantity = 12,
                        reservedQuantity = 0,
                        status = StockStatus.IN_STOCK,
                    ),
                )
            )
        }
    }

    private class StaticPricingRepository : PricingRepository {
        override suspend fun getFlashSale(sku: ProductSku): Result<FlashSale?> = Ok(null)
        override suspend fun listActiveDiscounts(): Result<List<PromotionDiscount>> = Ok(emptyList())
        override suspend fun computePriceIndication(
            sku: ProductSku,
            categorySlug: CategorySlug,
            merchantPrincipalId: PrincipalId,
            catalogPrice: String,
            currency: String,
        ): Result<ProductPriceIndication> {
            return Ok(
                ProductPriceIndication(
                    catalogPrice = catalogPrice,
                    effectivePrice = catalogPrice,
                    currency = currency,
                    appliedFlashSale = null,
                    appliedDiscount = null,
                    applicableDiscounts = persistentListOf(),
                )
            )
        }

        override suspend fun getVoucherTerms(code: VoucherCode): Result<VoucherTerms> =
            Err(NotFoundFailure(code = "VOUCHER_NOT_FOUND"))

        override suspend fun previewVoucher(
            code: VoucherCode,
            cartSubtotal: BigDecimal,
            merchantPrincipalId: PrincipalId?,
        ): Result<VoucherTerms?> = Ok(null)
    }

    private class EmptyReviewRepository : ReviewRepository {
        private val emptyPage = ReviewPage(
            averageRating = 0.0,
            totalReviews = 0,
            currentPage = 1,
            lastPage = 1,
            items = persistentListOf(),
        )

        override suspend fun getProductReviews(sku: ProductSku, page: Int): Result<ReviewPage> = Ok(emptyPage)
        override suspend fun getMerchantReviews(merchantPrincipalId: PrincipalId, page: Int): Result<ReviewPage> =
            Ok(emptyPage)

        override suspend fun listLocalOrderReviews(orderId: OrderId): Result<List<SubmittedReviewRecord>> =
            Ok(emptyList())

        override suspend fun syncMyOrderReviews(orderId: OrderId): Result<List<SubmittedReviewRecord>> =
            Ok(emptyList())

        override suspend fun listAllConfirmedReviews(): Result<List<SubmittedReviewRecord>> = Ok(emptyList())
        override suspend fun submitProductReview(input: CreateProductReviewInput): Result<ReviewSubmissionOutcome> =
            error("Unused")

        override suspend fun submitDriverRating(input: CreateDriverRatingInput): Result<ReviewSubmissionOutcome> =
            error("Unused")

        override suspend fun syncPendingReviews(): OutboxFlushOutcome = OutboxFlushOutcome.COMPLETED
    }

    private class InMemoryCartRepository : CartRepository {
        var currentCart: Cart = Cart(
            customerPrincipalId = PrincipalId("buyer-1"),
            items = persistentListOf(),
            appliedVoucherCode = null,
            subtotal = BigDecimal.ZERO,
            updatedAt = "2026-12-28T00:00:00Z",
        )
            private set

        fun seedItem() {
            currentCart = Cart(
                customerPrincipalId = PrincipalId("buyer-1"),
                items = persistentListOf(
                    CartItem(
                        productId = ProductSku(SAMPLE_PRODUCT_SKU),
                        productTitle = SAMPLE_PRODUCT_TITLE,
                        unitPrice = BigDecimal("250000"),
                        quantity = 1,
                        categoryId = "coffee",
                        merchantPrincipalId = PrincipalId("merch-1"),
                        merchantStoreName = "Kopi Nusantara",
                        lineTotal = BigDecimal("250000"),
                    )
                ),
                appliedVoucherCode = null,
                subtotal = BigDecimal("250000"),
                updatedAt = "2026-12-28T00:00:00Z",
            )
        }

        override suspend fun getCart(): Result<Cart> = Ok(currentCart)

        override suspend fun addCartItem(sku: ProductSku, quantity: Int): Result<Cart> {
            seedItem()
            return Ok(currentCart)
        }

        override suspend fun updateCartItem(sku: ProductSku, quantity: Int): Result<Cart> = Ok(currentCart)
        override suspend fun removeCartItem(sku: ProductSku): Result<Cart> = Ok(currentCart)
        override suspend fun applyCartVoucher(code: VoucherCode): Result<Cart> = Ok(currentCart)
        override suspend fun removeCartVoucher(): Result<Cart> = Ok(currentCart)
        override suspend fun clearCart(): Result<UnitSentinel> {
            currentCart = currentCart.copy(items = persistentListOf(), subtotal = BigDecimal.ZERO)
            return Ok(UnitSentinel)
        }
    }

    private class StaticProfileRepository : ProfileRepository {
        private val profile = DeliveryProfile(
            id = 1L,
            accountId = AccountId(1L),
            fullName = "Wildan",
            phoneNumber = "081234567890",
            streetAddress = "Jl. Sudirman No. 10",
            city = "Jakarta",
            postalCode = "10220",
            avatarUrl = null,
            latitude = -6.2,
            longitude = 106.8,
            geocodedAt = "2026-12-28T00:00:00Z",
            isConfirmed = true,
        )

        override suspend fun getCachedProfile(): DeliveryProfile = profile
        override suspend fun getProfile(): Result<DeliveryProfile> = Ok(profile)
        override suspend fun updateProfile(input: UpdateDeliveryProfileInput): Result<ProfileUpdateOutcome> =
            error("Unused")
    }

    private class InMemoryWalletRepository(
        private val initialBalance: BigDecimal,
    ) : WalletRepository {
        val submittedInputs: MutableList<CreateTopUpInput> = mutableListOf()
        private val tracked: MutableList<TrackedTopUpItem> = mutableListOf()

        override suspend fun getWalletBalance(): Result<CustomerWallet> {
            return Ok(
                CustomerWallet(
                    id = 1L,
                    ownerPrincipalId = PrincipalId("buyer-1"),
                    exists = true,
                    availableBalance = initialBalance,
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
                    activePendingCount = tracked.count { it.isAwaitingSettlement }.toLong(),
                    activePendingReferenceNumber = tracked.firstOrNull { it.isAwaitingSettlement }?.referenceNumber,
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
                        TopUpPaymentMethod.MIDTRANS_QRIS to TopUpMethodPolicy(
                            method = TopUpPaymentMethod.MIDTRANS_QRIS,
                            minimumAmount = BigDecimal("10000"),
                            adminFeeType = TopUpAdminFeeType.PERCENTAGE_BPS_CEIL,
                            adminFeeAmount = BigDecimal.ZERO,
                            adminFeeBps = 70,
                            expiryMinutes = 30,
                            supportedBanks = persistentListOf(),
                        ),
                    ),
                )
            )
        }

        override suspend fun listTrackedTopUps(): Result<List<TrackedTopUpItem>> = Ok(tracked.toList())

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
            val record = TopUpRecord(
                referenceNumber = TopUpReference("TOPUP-JOURNEY-01"),
                status = TopUpStatus.PENDING,
                amount = BigDecimal.valueOf(input.amountRupiah),
                adminFee = BigDecimal("1134"),
                totalAmount = BigDecimal.valueOf(input.amountRupiah + 1134L),
                paymentMethod = input.paymentMethod,
                instructions = TopUpInstructions(
                    bank = null,
                    virtualAccountNumber = null,
                    qrCodeUrl = "https://api.kinetix.invalid/qris/journey",
                    expiresAt = "2026-12-29T12:00:00Z",
                ),
            )
            tracked.add(
                TrackedTopUpItem(
                    idempotencyKey = IdempotencyKey("idem-journey-1"),
                    state = PendingTransactionState.AWAITING_SETTLEMENT,
                    requestedAmountRupiah = input.amountRupiah,
                    requestedPaymentMethod = input.paymentMethod,
                    requestedBank = input.bank,
                    referenceNumber = record.referenceNumber,
                    status = record.status,
                    liveRecord = record,
                    createdAtEpochSeconds = 1_750_000_000L,
                    updatedAtEpochSeconds = 1_750_000_000L,
                )
            )
            return Ok(record)
        }

        override suspend fun retryPendingTopUp(idempotencyKey: IdempotencyKey): Result<TopUpRecord> = error("Unused")
        override suspend fun dismissPendingTopUp(idempotencyKey: IdempotencyKey): Result<UnitSentinel> =
            Ok(UnitSentinel)

        override suspend fun refreshTopUpStatus(
            referenceNumber: TopUpReference,
            idempotencyKey: IdempotencyKey?,
        ): Result<TopUpRecord> {
            val match = tracked.firstOrNull { it.referenceNumber == referenceNumber }?.liveRecord
                ?: return Err(NotFoundFailure(code = "TOPUP_NOT_FOUND"))
            return Ok(match)
        }

        override suspend fun cancelTopUp(
            referenceNumber: TopUpReference,
            idempotencyKey: IdempotencyKey?,
        ): Result<TopUpRecord> = error("Unused")
    }

    private class InMemoryCheckoutRepository(
        private val cartRepo: InMemoryCartRepository,
    ) : CheckoutRepository {
        var lastPlacedOrder: PlacedOrder? = null
            private set

        override suspend fun getUnfinishedCheckout(): Result<UnfinishedCheckoutAttempt?> = Ok(null)

        override suspend fun quoteCheckout(
            shippingAddress: String,
            shippingServiceTier: ShippingServiceTier?,
            voucherCode: String?,
        ): Result<CheckoutQuote> {
            val tier = shippingServiceTier ?: ShippingServiceTier.KINETIX_REGULAR
            return Ok(
                CheckoutQuote(
                    merchantPrincipalId = PrincipalId("merch-1"),
                    merchantStoreName = "Kopi Nusantara",
                    subtotal = BigDecimal("250000"),
                    discountAmount = BigDecimal.ZERO,
                    appliedVoucher = null,
                    selectedServiceTier = tier,
                    baseShippingFee = BigDecimal("12000"),
                    shippingDiscount = BigDecimal.ZERO,
                    finalShippingFee = BigDecimal("12000"),
                    finalTotal = BigDecimal("262000"),
                    distanceKm = 4.2,
                    parcelWeightGrams = 250,
                    tiers = persistentListOf(
                        ShippingTierQuote(
                            serviceTier = ShippingServiceTier.KINETIX_REGULAR,
                            serviceName = "Regular",
                            estimatedDeliveryTime = "1 - 3 Hari",
                            distanceKm = 4.2,
                            isAvailable = true,
                            unavailableReason = null,
                            baseShippingFee = BigDecimal("12000"),
                            estimatedFinalTotal = BigDecimal("262000"),
                        )
                    ),
                )
            )
        }

        override suspend fun placeOrder(
            input: CheckoutInput,
            turnstileToken: String?,
        ): Result<PlacedOrder> {
            val placed = PlacedOrder(
                id = OrderId(PLACED_ORDER_ID),
                orderNumber = OrderNumber(PLACED_ORDER_NUMBER),
                customerPrincipalId = PrincipalId("buyer-1"),
                merchantPrincipalId = PrincipalId("merch-1"),
                driverPrincipalId = null,
                status = OrderStatus.PAID,
                subtotal = BigDecimal("250000"),
                discountAmount = BigDecimal.ZERO,
                appliedVoucher = null,
                finalTotal = BigDecimal("262000"),
                shippingAddress = input.shippingAddress,
                shippingServiceTier = (input.shippingServiceTier ?: ShippingServiceTier.KINETIX_REGULAR).wireName,
                baseShippingFee = BigDecimal("12000"),
                shippingDiscount = BigDecimal.ZERO,
                finalShippingFee = BigDecimal("12000"),
                distanceKm = 4.2,
                shippingQuoteBasis = "DISTANCE_QUOTED",
                createdAt = "2026-12-28T06:00:00Z",
                items = persistentListOf(
                    OrderItem(
                        id = "order-item-1",
                        productId = ProductSku(SAMPLE_PRODUCT_SKU),
                        productTitle = SAMPLE_PRODUCT_TITLE,
                        unitPrice = BigDecimal("250000"),
                        quantity = 1,
                        lineSubtotal = BigDecimal("250000"),
                        merchantStoreName = "Kopi Nusantara",
                    )
                ),
            )
            lastPlacedOrder = placed
            cartRepo.clearCart()
            return Ok(placed)
        }

        override suspend fun retryUnfinishedCheckout(
            idempotencyKey: IdempotencyKey,
            turnstileToken: String?,
        ): Result<PlacedOrder> = error("Unused")

        override suspend fun discardUnfinishedCheckout(idempotencyKey: IdempotencyKey): Result<UnitSentinel> =
            Ok(UnitSentinel)

        override suspend fun getOrder(orderId: OrderId): Result<PlacedOrder> {
            val placed = lastPlacedOrder ?: return Err(NotFoundFailure(code = "ORDER_NOT_FOUND"))
            return Ok(placed)
        }

        override suspend fun pollWaitingRoom(): Result<WaitingRoomStatus> = error("Unused")
    }

    private class InMemoryOrderRepository(
        private val checkoutRepo: InMemoryCheckoutRepository,
    ) : OrderRepository {
        override suspend fun listMyOrders(status: OrderStatus?, page: Int, pageSize: Int): Result<OrderPage> {
            val orders = listOfNotNull(checkoutRepo.lastPlacedOrder)
            return Ok(
                OrderPage(
                    items = persistentListOf(*orders.toTypedArray()),
                    page = page,
                    pageSize = pageSize,
                    totalCount = orders.size,
                )
            )
        }

        override suspend fun getOrder(orderId: OrderId): Result<PlacedOrder> = checkoutRepo.getOrder(orderId)
    }

    private class AllEnabledFeatureFlags : FeatureFlagProvider {
        override fun isForceUpdateRequired(currentVersionCode: Int): Boolean = false
        override fun isCheckoutEnabled(): Boolean = true
        override fun isWalletTopUpEnabled(): Boolean = true
        override fun isLiveTrackingEnabled(): Boolean = true
        override fun isOutboxSyncEnabled(): Boolean = true
        override suspend fun refreshFlags(): Boolean = true
    }

    private companion object {
        private const val SAMPLE_PRODUCT_SKU = "KOPI-GAYO-250"
        private const val SAMPLE_PRODUCT_TITLE = "Kopi Arabika Gayo 250g"
        private const val PLACED_ORDER_ID = "019a0000-0000-7000-8000-000000000777"
        private const val PLACED_ORDER_NUMBER = "ORD-20261229-JOURNEY1"
    }
}
