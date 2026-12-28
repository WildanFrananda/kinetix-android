package com.kinetix.shop.ui.screens.root

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.kinetix.shop.R
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.routes.CartRoute
import com.kinetix.shop.routes.CheckoutRoute
import com.kinetix.shop.routes.DeliveryAddressRoute
import com.kinetix.shop.routes.HomeRoute
import com.kinetix.shop.routes.LiveTrackingRoute
import com.kinetix.shop.routes.OrderDetailRoute
import com.kinetix.shop.routes.OrderReviewsRoute
import com.kinetix.shop.routes.OrdersRoute
import com.kinetix.shop.routes.ProductDetailRoute
import com.kinetix.shop.routes.ProfileRoute
import com.kinetix.shop.routes.RegisterRoute
import com.kinetix.shop.routes.SearchRoute
import com.kinetix.shop.routes.SignInRoute
import com.kinetix.shop.routes.TwoFactorSettingsRoute
import com.kinetix.shop.routes.TwoFactorVerifyRoute
import com.kinetix.shop.routes.WalletRoute
import com.kinetix.shop.state.common.FormAuthenticatedUiState
import com.kinetix.shop.state.common.FormChallengeExpiredUiState
import com.kinetix.shop.state.common.FormMfaChallengeUiState
import com.kinetix.shop.ui.components.CartSkeleton
import com.kinetix.shop.ui.components.CheckoutSkeleton
import com.kinetix.shop.ui.components.LiveTrackingSkeleton
import com.kinetix.shop.ui.components.OrderDetailSkeleton
import com.kinetix.shop.ui.components.OrderReviewsSkeleton
import com.kinetix.shop.ui.components.OrdersSkeleton
import com.kinetix.shop.ui.components.ProfileSkeleton
import com.kinetix.shop.ui.components.WalletSkeleton
import com.kinetix.shop.ui.screens.auth.RegisterScreen
import com.kinetix.shop.ui.screens.auth.SignInScreen
import com.kinetix.shop.ui.screens.auth.TwoFactorSettingsScreen
import com.kinetix.shop.ui.screens.auth.TwoFactorVerifyScreen
import com.kinetix.shop.ui.screens.cart.CartScreen
import com.kinetix.shop.ui.screens.catalog.HomeScreen
import com.kinetix.shop.ui.screens.catalog.ProductDetailScreen
import com.kinetix.shop.ui.screens.checkout.CheckoutScreen
import com.kinetix.shop.ui.screens.config.ForceUpdateScreen
import com.kinetix.shop.ui.screens.order.OrderDetailScreen
import com.kinetix.shop.ui.screens.order.OrdersScreen
import com.kinetix.shop.ui.screens.profile.DeliveryAddressScreen
import com.kinetix.shop.ui.screens.profile.ProfileScreen
import com.kinetix.shop.ui.screens.review.OrderReviewsScreen
import com.kinetix.shop.ui.screens.search.SearchScreen
import com.kinetix.shop.ui.screens.tracking.LiveTrackingScreen
import com.kinetix.shop.ui.screens.wallet.WalletScreen
import com.kinetix.shop.viewmodels.auth.RegisterViewModel
import com.kinetix.shop.viewmodels.auth.SignInViewModel
import com.kinetix.shop.viewmodels.auth.TwoFactorSettingsViewModel
import com.kinetix.shop.viewmodels.auth.TwoFactorVerifyViewModel
import com.kinetix.shop.viewmodels.cart.CartViewModel
import com.kinetix.shop.viewmodels.catalog.HomeCatalogViewModel
import com.kinetix.shop.viewmodels.catalog.ProductDetailViewModel
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel
import com.kinetix.shop.viewmodels.order.OrderDetailViewModel
import com.kinetix.shop.viewmodels.order.OrdersViewModel
import com.kinetix.shop.viewmodels.profile.ProfileViewModel
import com.kinetix.shop.viewmodels.review.OrderReviewsViewModel
import com.kinetix.shop.viewmodels.root.AppRootViewModel
import com.kinetix.shop.viewmodels.search.SearchViewModel
import com.kinetix.shop.viewmodels.tracking.LiveTrackingViewModel
import com.kinetix.shop.viewmodels.wallet.WalletViewModel

private val RootEaseOutCurve = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

@Composable
fun AppRootScreen(
    viewModel: AppRootViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val forceUpdateRequired by viewModel.forceUpdateRequired.collectAsStateWithLifecycle()
    val unfinishedTopUpCount by viewModel.unfinishedTopUpCount.collectAsStateWithLifecycle()
    val unfinishedCheckoutCount by viewModel.unfinishedCheckoutCount.collectAsStateWithLifecycle()
    val pendingDeepLinkOrderId by viewModel.pendingDeepLinkOrderId.collectAsStateWithLifecycle()
    var pendingAuthTarget by rememberSaveable { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (forceUpdateRequired) {
        ForceUpdateScreen(
            onRecheck = { viewModel.onAppForegrounded() },
        )
        return
    }

    val isSignedIn = sessionState is SessionSignedIn
    val isOnHome = currentDestination?.hasRoute<HomeRoute>() == true
    val isOnSearch = currentDestination?.hasRoute<SearchRoute>() == true
    val isOnCart = currentDestination?.hasRoute<CartRoute>() == true
    val isOnCheckout = currentDestination?.hasRoute<CheckoutRoute>() == true
    val isOnOrders = currentDestination?.hasRoute<OrdersRoute>() == true
    val isOnOrderDetail = currentDestination?.hasRoute<OrderDetailRoute>() == true
    val isOnOrderReviews = currentDestination?.hasRoute<OrderReviewsRoute>() == true
    val isOnLiveTracking = currentDestination?.hasRoute<LiveTrackingRoute>() == true
    val isOnWallet = currentDestination?.hasRoute<WalletRoute>() == true
    val isOnProfile = currentDestination?.hasRoute<ProfileRoute>() == true
    val isOnDeliveryAddress = currentDestination?.hasRoute<DeliveryAddressRoute>() == true
    val isOnTwoFactorSettings = currentDestination?.hasRoute<TwoFactorSettingsRoute>() == true
    val isOnTopLevel = isTopLevelDestination(currentDestination)

    val windowContainerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val windowWidthDp = with(density) { windowContainerSize.width.toDp() }
    val windowHeightDp = with(density) { windowContainerSize.height.toDp() }
    val useNavigationRail = windowWidthDp >= 600.dp || windowHeightDp < 480.dp

    LaunchedEffect(pendingDeepLinkOrderId, sessionState) {
        val orderId = pendingDeepLinkOrderId ?: return@LaunchedEffect
        if (sessionState is SessionRestoring) {
            return@LaunchedEffect
        }
        viewModel.consumePendingDeepLinkOrderId()
        if (sessionState is SessionSignedIn) {
            navController.navigate(OrderDetailRoute(orderId = orderId.value)) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "order_detail:${orderId.value}"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(sessionState, currentDestination) {
        if (sessionState !is SessionSignedOut) {
            return@LaunchedEffect
        }
        when {
            isOnCart -> {
                pendingAuthTarget = "cart"
                navController.navigate(SignInRoute) {
                    popUpTo<CartRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnCheckout -> {
                pendingAuthTarget = "checkout"
                navController.navigate(SignInRoute) {
                    popUpTo<CheckoutRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnOrders -> {
                pendingAuthTarget = "orders"
                navController.navigate(SignInRoute) {
                    popUpTo<OrdersRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnOrderDetail -> {
                val detailId = backStackEntry?.toRoute<OrderDetailRoute>()?.orderId
                pendingAuthTarget = if (!detailId.isNullOrBlank()) "order_detail:$detailId" else "orders"
                navController.navigate(SignInRoute) {
                    popUpTo<OrderDetailRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnOrderReviews -> {
                val reviewOrderId = backStackEntry?.toRoute<OrderReviewsRoute>()?.orderId
                pendingAuthTarget = if (!reviewOrderId.isNullOrBlank()) "order_reviews:$reviewOrderId" else "orders"
                navController.navigate(SignInRoute) {
                    popUpTo<OrderReviewsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnLiveTracking -> {
                val trackingId = backStackEntry?.toRoute<LiveTrackingRoute>()?.orderId
                pendingAuthTarget = if (!trackingId.isNullOrBlank()) "live_tracking:$trackingId" else "orders"
                navController.navigate(SignInRoute) {
                    popUpTo<LiveTrackingRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnWallet -> {
                pendingAuthTarget = "wallet"
                navController.navigate(SignInRoute) {
                    popUpTo<WalletRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnProfile -> {
                pendingAuthTarget = "profile"
                navController.navigate(SignInRoute) {
                    popUpTo<ProfileRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnDeliveryAddress -> {
                pendingAuthTarget = "delivery_address"
                navController.navigate(SignInRoute) {
                    popUpTo<DeliveryAddressRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnTwoFactorSettings -> {
                pendingAuthTarget = "two_factor_settings"
                navController.navigate(SignInRoute) {
                    popUpTo<TwoFactorSettingsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    fun navigateTopLevelTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToWallet() {
        if (isSignedIn) {
            navController.navigate(WalletRoute) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "wallet"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToCheckout() {
        if (isSignedIn) {
            navController.navigate(CheckoutRoute) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "checkout"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToOrders() {
        if (isSignedIn) {
            navController.navigate(OrdersRoute) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "orders"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToDeliveryAddress() {
        if (isSignedIn) {
            navController.navigate(DeliveryAddressRoute) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "delivery_address"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToOrderDetail(orderId: OrderId) {
        if (isSignedIn) {
            navController.navigate(OrderDetailRoute(orderId = orderId.value)) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "order_detail:${orderId.value}"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToLiveTracking(orderId: OrderId) {
        if (isSignedIn) {
            navController.navigate(LiveTrackingRoute(orderId = orderId.value)) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "live_tracking:${orderId.value}"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun navigateToOrderReviews(orderId: OrderId) {
        if (isSignedIn) {
            navController.navigate(OrderReviewsRoute(orderId = orderId.value)) { launchSingleTop = true }
        } else {
            pendingAuthTarget = "order_reviews:${orderId.value}"
            navController.navigate(SignInRoute) { launchSingleTop = true }
        }
    }

    fun handleAuthenticated() {
        val target = pendingAuthTarget
        pendingAuthTarget = null
        navController.popBackStack<SignInRoute>(inclusive = true)
        when {
            target == "cart" -> navigateTopLevelTab(CartRoute)
            target == "checkout" -> navController.navigate(CheckoutRoute) { launchSingleTop = true }
            target == "orders" -> navController.navigate(OrdersRoute) { launchSingleTop = true }
            target == "delivery_address" -> navController.navigate(DeliveryAddressRoute) { launchSingleTop = true }
            target != null && target.startsWith("order_detail:") -> {
                val orderId = target.removePrefix("order_detail:")
                if (orderId.isNotBlank()) {
                    navController.navigate(OrderDetailRoute(orderId = orderId)) { launchSingleTop = true }
                }
            }
            target != null && target.startsWith("live_tracking:") -> {
                val orderId = target.removePrefix("live_tracking:")
                if (orderId.isNotBlank()) {
                    navController.navigate(LiveTrackingRoute(orderId = orderId)) { launchSingleTop = true }
                }
            }
            target != null && target.startsWith("order_reviews:") -> {
                val orderId = target.removePrefix("order_reviews:")
                if (orderId.isNotBlank()) {
                    navController.navigate(OrderReviewsRoute(orderId = orderId)) { launchSingleTop = true }
                }
            }
            target == "wallet" -> navController.navigate(WalletRoute) { launchSingleTop = true }
            target == "profile" -> navigateTopLevelTab(ProfileRoute)
            target == "two_factor_settings" -> navController.navigate(TwoFactorSettingsRoute) {
                launchSingleTop = true
            }
            else -> Unit
        }
    }

    val subScreenTitle = resolveSubScreenTitle(currentDestination)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppRootTopBar(
                isTopLevelTab = isOnTopLevel,
                subScreenTitle = subScreenTitle,
                canNavigateBack = navController.previousBackStackEntry != null,
                showUnfinishedTopUpBanner = unfinishedTopUpCount > 0 && !isOnWallet,
                showUnfinishedCheckoutBanner = unfinishedCheckoutCount > 0 && !isOnCheckout,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToWallet = { navigateToWallet() },
                onNavigateToCheckout = { navigateToCheckout() },
            )
        },
        bottomBar = {
            if (isOnTopLevel && !useNavigationRail) {
                AppRootNavigationChrome(
                    isRail = false,
                    isSignedIn = isSignedIn,
                    isOnHome = isOnHome,
                    isOnSearch = isOnSearch,
                    isOnCart = isOnCart,
                    isOnProfile = isOnProfile,
                    onSelectHome = { navigateTopLevelTab(HomeRoute) },
                    onSelectSearch = { navigateTopLevelTab(SearchRoute()) },
                    onSelectCart = {
                        if (isSignedIn) {
                            navigateTopLevelTab(CartRoute)
                        } else {
                            pendingAuthTarget = "cart"
                            navController.navigate(SignInRoute) { launchSingleTop = true }
                        }
                    },
                    onSelectProfile = {
                        if (isSignedIn) {
                            navigateTopLevelTab(ProfileRoute)
                        } else {
                            pendingAuthTarget = "profile"
                            navController.navigate(SignInRoute) { launchSingleTop = true }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isOnTopLevel && useNavigationRail) {
                AppRootNavigationChrome(
                    isRail = true,
                    isSignedIn = isSignedIn,
                    isOnHome = isOnHome,
                    isOnSearch = isOnSearch,
                    isOnCart = isOnCart,
                    isOnProfile = isOnProfile,
                    onSelectHome = { navigateTopLevelTab(HomeRoute) },
                    onSelectSearch = { navigateTopLevelTab(SearchRoute()) },
                    onSelectCart = {
                        if (isSignedIn) {
                            navigateTopLevelTab(CartRoute)
                        } else {
                            pendingAuthTarget = "cart"
                            navController.navigate(SignInRoute) { launchSingleTop = true }
                        }
                    },
                    onSelectProfile = {
                        if (isSignedIn) {
                            navigateTopLevelTab(ProfileRoute)
                        } else {
                            pendingAuthTarget = "profile"
                            navController.navigate(SignInRoute) { launchSingleTop = true }
                        }
                    },
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = { resolveRootEnterTransition() },
                    exitTransition = { resolveRootExitTransition() },
                    popEnterTransition = { resolveRootPopEnterTransition() },
                    popExitTransition = { resolveRootPopExitTransition() },
                ) {
                    composable<HomeRoute> {
                        val homeViewModel: HomeCatalogViewModel = hiltViewModel()
                        HomeScreen(
                            viewModel = homeViewModel,
                            onSelectProduct = { sku ->
                                navController.navigate(ProductDetailRoute(sku = sku.value))
                            },
                        )
                    }
                    composable<SearchRoute> { entry ->
                        val route = entry.toRoute<SearchRoute>()
                        val searchViewModel: SearchViewModel = hiltViewModel()
                        SearchScreen(
                            initialQuery = route.initialQuery,
                            viewModel = searchViewModel,
                            onSelectProduct = { sku ->
                                navController.navigate(ProductDetailRoute(sku = sku.value))
                            },
                        )
                    }
                    composable<ProductDetailRoute> {
                        val productDetailViewModel: ProductDetailViewModel = hiltViewModel()
                        ProductDetailScreen(
                            viewModel = productDetailViewModel,
                            isSignedIn = isSignedIn,
                            onRequireSignIn = {
                                navController.navigate(SignInRoute) { launchSingleTop = true }
                            },
                        )
                    }
                    composable<CartRoute> {
                        when (sessionState) {
                            is SessionRestoring -> CartSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "cart"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val cartViewModel: CartViewModel = hiltViewModel()
                                CartScreen(
                                    viewModel = cartViewModel,
                                    onProceedToCheckout = { navigateToCheckout() },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<CheckoutRoute> {
                        when (sessionState) {
                            is SessionRestoring -> CheckoutSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "checkout"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val checkoutViewModel: CheckoutViewModel = hiltViewModel()
                                val checkoutLifecycleOwner = LocalLifecycleOwner.current
                                DisposableEffect(checkoutLifecycleOwner, checkoutViewModel) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_START -> checkoutViewModel.onScreenStarted()
                                            Lifecycle.Event.ON_STOP -> checkoutViewModel.onScreenStopped()
                                            else -> Unit
                                        }
                                    }
                                    checkoutLifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        checkoutViewModel.onScreenStopped()
                                        viewModel.refreshPendingTransactions()
                                        checkoutLifecycleOwner.lifecycle.removeObserver(observer)
                                    }
                                }
                                CheckoutScreen(
                                    viewModel = checkoutViewModel,
                                    onNavigateToWallet = { navigateToWallet() },
                                    onViewOrder = { orderId ->
                                        navController.navigate(OrderDetailRoute(orderId = orderId.value)) {
                                            popUpTo<CheckoutRoute> { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onBackToCart = { navController.popBackStack() },
                                    onContinueShopping = { navigateTopLevelTab(HomeRoute) },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<OrdersRoute> {
                        when (sessionState) {
                            is SessionRestoring -> OrdersSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "orders"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val ordersViewModel: OrdersViewModel = hiltViewModel()
                                OrdersScreen(
                                    viewModel = ordersViewModel,
                                    onSelectOrder = { orderId -> navigateToOrderDetail(orderId) },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<OrderDetailRoute> { entry ->
                        when (sessionState) {
                            is SessionRestoring -> OrderDetailSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    val detailId = entry.toRoute<OrderDetailRoute>().orderId
                                    pendingAuthTarget = "order_detail:$detailId"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val orderDetailViewModel: OrderDetailViewModel = hiltViewModel()
                                OrderDetailScreen(
                                    viewModel = orderDetailViewModel,
                                    onTrackDelivery = { orderId -> navigateToLiveTracking(orderId) },
                                    onReviewOrder = { orderId -> navigateToOrderReviews(orderId) },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<OrderReviewsRoute> { entry ->
                        when (sessionState) {
                            is SessionRestoring -> OrderReviewsSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    val reviewOrderId = entry.toRoute<OrderReviewsRoute>().orderId
                                    pendingAuthTarget = "order_reviews:$reviewOrderId"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val orderReviewsViewModel: OrderReviewsViewModel = hiltViewModel()
                                OrderReviewsScreen(
                                    viewModel = orderReviewsViewModel,
                                    onBackToOrder = { navController.popBackStack() },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<LiveTrackingRoute> { entry ->
                        when (sessionState) {
                            is SessionRestoring -> LiveTrackingSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    val trackingId = entry.toRoute<LiveTrackingRoute>().orderId
                                    pendingAuthTarget = "live_tracking:$trackingId"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val trackingViewModel: LiveTrackingViewModel = hiltViewModel()
                                val trackingLifecycleOwner = LocalLifecycleOwner.current
                                DisposableEffect(trackingLifecycleOwner, trackingViewModel) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_START -> trackingViewModel.onScreenStarted()
                                            Lifecycle.Event.ON_STOP -> trackingViewModel.onScreenStopped()
                                            else -> Unit
                                        }
                                    }
                                    trackingLifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        trackingViewModel.onScreenStopped()
                                        trackingLifecycleOwner.lifecycle.removeObserver(observer)
                                    }
                                }
                                LiveTrackingScreen(
                                    viewModel = trackingViewModel,
                                    onBackToOrder = { navController.popBackStack() },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<WalletRoute> {
                        when (sessionState) {
                            is SessionRestoring -> WalletSkeleton(modifier = Modifier.padding(16.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "wallet"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val walletViewModel: WalletViewModel = hiltViewModel()
                                val walletLifecycleOwner = LocalLifecycleOwner.current
                                DisposableEffect(walletLifecycleOwner, walletViewModel) {
                                    val observer = LifecycleEventObserver { _, event ->
                                        when (event) {
                                            Lifecycle.Event.ON_START -> walletViewModel.onScreenStarted()
                                            Lifecycle.Event.ON_STOP -> walletViewModel.onScreenStopped()
                                            else -> Unit
                                        }
                                    }
                                    walletLifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose {
                                        walletViewModel.onScreenStopped()
                                        viewModel.refreshPendingTransactions()
                                        walletLifecycleOwner.lifecycle.removeObserver(observer)
                                    }
                                }
                                WalletScreen(viewModel = walletViewModel)
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<SignInRoute> {
                        val signInViewModel: SignInViewModel = hiltViewModel()
                        val signInState by signInViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(signInState) {
                            when (signInState) {
                                is FormAuthenticatedUiState -> {
                                    handleAuthenticated()
                                    signInViewModel.consumeNavigationEvent()
                                }
                                is FormMfaChallengeUiState -> {
                                    navController.navigate(TwoFactorVerifyRoute) { launchSingleTop = true }
                                    signInViewModel.consumeNavigationEvent()
                                }
                                else -> Unit
                            }
                        }
                        SignInScreen(
                            viewModel = signInViewModel,
                            onNavigateToRegister = {
                                navController.navigate(RegisterRoute) { launchSingleTop = true }
                            },
                        )
                    }
                    composable<RegisterRoute> {
                        val registerViewModel: RegisterViewModel = hiltViewModel()
                        val registerState by registerViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(registerState) {
                            if (registerState is FormAuthenticatedUiState) {
                                handleAuthenticated()
                                registerViewModel.consumeNavigationEvent()
                            }
                        }
                        RegisterScreen(
                            viewModel = registerViewModel,
                            onNavigateToSignIn = {
                                navController.popBackStack<SignInRoute>(inclusive = false)
                            },
                        )
                    }
                    composable<TwoFactorVerifyRoute> {
                        val twoFactorVerifyViewModel: TwoFactorVerifyViewModel = hiltViewModel()
                        val verifyState by twoFactorVerifyViewModel.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(verifyState) {
                            when (verifyState) {
                                is FormAuthenticatedUiState -> {
                                    handleAuthenticated()
                                    twoFactorVerifyViewModel.consumeNavigationEvent()
                                }
                                is FormChallengeExpiredUiState -> {
                                    navController.popBackStack<SignInRoute>(inclusive = false)
                                    twoFactorVerifyViewModel.consumeNavigationEvent()
                                }
                                else -> Unit
                            }
                        }
                        TwoFactorVerifyScreen(viewModel = twoFactorVerifyViewModel)
                    }
                    composable<TwoFactorSettingsRoute> {
                        when (sessionState) {
                            is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "two_factor_settings"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val settingsViewModel: TwoFactorSettingsViewModel = hiltViewModel()
                                TwoFactorSettingsScreen(viewModel = settingsViewModel)
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<DeliveryAddressRoute> {
                        when (sessionState) {
                            is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "delivery_address"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val profileViewModel: ProfileViewModel = hiltViewModel()
                                DeliveryAddressScreen(viewModel = profileViewModel)
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                    composable<ProfileRoute> {
                        when (val state = sessionState) {
                            is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                            is SessionUnreadable -> SessionUnreadableBlock(
                                onSignInAgain = {
                                    pendingAuthTarget = "profile"
                                    navController.navigate(SignInRoute) { launchSingleTop = true }
                                },
                            )
                            is SessionSignedIn -> {
                                val activeSession = state.session
                                val profileViewModel: ProfileViewModel = hiltViewModel()
                                ProfileScreen(
                                    email = activeSession.email,
                                    accountId = activeSession.accountId.value,
                                    principalId = activeSession.principalId.value,
                                    viewModel = profileViewModel,
                                    onNavigateToWallet = { navigateToWallet() },
                                    onNavigateToOrders = { navigateToOrders() },
                                    onNavigateToDeliveryAddress = { navigateToDeliveryAddress() },
                                    onNavigateToTwoFactorSettings = {
                                        navController.navigate(TwoFactorSettingsRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onSignOut = {
                                        viewModel.signOut()
                                        pendingAuthTarget = null
                                        navController.navigate(HomeRoute) {
                                            popUpTo<HomeRoute> { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                            is SessionSignedOut -> Unit
                        }
                    }
                }
            }
        }
    }
}

private fun isTopLevelDestination(destination: NavDestination?): Boolean {
    return destination != null && (
        destination.hasRoute<HomeRoute>() ||
            destination.hasRoute<SearchRoute>() ||
            destination.hasRoute<CartRoute>() ||
            destination.hasRoute<ProfileRoute>()
        )
}

@Composable
private fun resolveSubScreenTitle(destination: NavDestination?): String? {
    return when {
        destination == null -> null
        destination.hasRoute<ProductDetailRoute>() -> stringResource(R.string.nav_product_detail)
        destination.hasRoute<CheckoutRoute>() -> stringResource(R.string.checkout_title)
        destination.hasRoute<WalletRoute>() -> stringResource(R.string.wallet_title)
        destination.hasRoute<OrdersRoute>() -> stringResource(R.string.orders_title)
        destination.hasRoute<OrderDetailRoute>() -> stringResource(R.string.order_detail_title)
        destination.hasRoute<LiveTrackingRoute>() -> stringResource(R.string.tracking_title)
        destination.hasRoute<OrderReviewsRoute>() -> stringResource(R.string.review_order_title)
        destination.hasRoute<DeliveryAddressRoute>() -> stringResource(R.string.nav_delivery_address)
        destination.hasRoute<TwoFactorSettingsRoute>() -> stringResource(R.string.nav_two_factor)
        destination.hasRoute<SignInRoute>() -> stringResource(R.string.sign_in_title)
        destination.hasRoute<RegisterRoute>() -> stringResource(R.string.register_title)
        destination.hasRoute<TwoFactorVerifyRoute>() -> stringResource(R.string.two_factor_verify_title)
        else -> null
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveRootEnterTransition(): EnterTransition {
    if (isTopLevelDestination(initialState.destination) && isTopLevelDestination(targetState.destination)) {
        return fadeIn(
            animationSpec = tween(
                durationMillis = 120,
                delayMillis = 40,
                easing = RootEaseOutCurve,
            ),
        )
    }
    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = 220,
            easing = RootEaseOutCurve,
        ),
        initialOffsetX = { fullWidth -> fullWidth / 6 },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = 150,
            delayMillis = 30,
            easing = RootEaseOutCurve,
        ),
    )
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveRootExitTransition(): ExitTransition {
    if (isTopLevelDestination(initialState.destination) && isTopLevelDestination(targetState.destination)) {
        return fadeOut(
            animationSpec = tween(
                durationMillis = 60,
                easing = RootEaseOutCurve,
            ),
        )
    }
    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = 200,
            easing = RootEaseOutCurve,
        ),
        targetOffsetX = { fullWidth -> -fullWidth / 12 },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = 80,
            easing = RootEaseOutCurve,
        ),
    )
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveRootPopEnterTransition(): EnterTransition {
    if (isTopLevelDestination(initialState.destination) && isTopLevelDestination(targetState.destination)) {
        return fadeIn(
            animationSpec = tween(
                durationMillis = 120,
                delayMillis = 40,
                easing = RootEaseOutCurve,
            ),
        )
    }
    return slideInHorizontally(
        animationSpec = tween(
            durationMillis = 210,
            easing = RootEaseOutCurve,
        ),
        initialOffsetX = { fullWidth -> -fullWidth / 8 },
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = 150,
            delayMillis = 30,
            easing = RootEaseOutCurve,
        ),
    )
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveRootPopExitTransition(): ExitTransition {
    if (isTopLevelDestination(initialState.destination) && isTopLevelDestination(targetState.destination)) {
        return fadeOut(
            animationSpec = tween(
                durationMillis = 60,
                easing = RootEaseOutCurve,
            ),
        )
    }
    return slideOutHorizontally(
        animationSpec = tween(
            durationMillis = 190,
            easing = RootEaseOutCurve,
        ),
        targetOffsetX = { fullWidth -> fullWidth / 6 },
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = 80,
            easing = RootEaseOutCurve,
        ),
    )
}
