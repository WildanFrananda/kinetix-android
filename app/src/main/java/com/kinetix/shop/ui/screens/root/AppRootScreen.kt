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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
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
import com.kinetix.shop.ui.screens.profile.ProfileScreen
import com.kinetix.shop.ui.screens.review.OrderReviewsScreen
import com.kinetix.shop.ui.screens.search.SearchScreen
import com.kinetix.shop.ui.screens.tracking.LiveTrackingScreen
import com.kinetix.shop.ui.screens.wallet.WalletScreen
import com.kinetix.shop.ui.theme.KinetixPalette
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
    val isOnTwoFactorSettings = currentDestination?.hasRoute<TwoFactorSettingsRoute>() == true
    val isOnProfileOrAuth =
        isOnProfile ||
            currentDestination?.hasRoute<SignInRoute>() == true ||
            currentDestination?.hasRoute<RegisterRoute>() == true

    LaunchedEffect(sessionState, currentDestination) {
        if (sessionState !is SessionSignedOut) {
            return@LaunchedEffect
        }
        if (isOnCart) {
            pendingAuthTarget = "cart"
            navController.navigate(SignInRoute) {
                popUpTo<CartRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnCheckout) {
            pendingAuthTarget = "checkout"
            navController.navigate(SignInRoute) {
                popUpTo<CheckoutRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnOrders) {
            pendingAuthTarget = "orders"
            navController.navigate(SignInRoute) {
                popUpTo<OrdersRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnOrderDetail) {
            val detailId = backStackEntry?.toRoute<OrderDetailRoute>()?.orderId
            pendingAuthTarget = if (!detailId.isNullOrBlank()) "order_detail:$detailId" else "orders"
            navController.navigate(SignInRoute) {
                popUpTo<OrderDetailRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnOrderReviews) {
            val reviewOrderId = backStackEntry?.toRoute<OrderReviewsRoute>()?.orderId
            pendingAuthTarget = if (!reviewOrderId.isNullOrBlank()) "order_reviews:$reviewOrderId" else "orders"
            navController.navigate(SignInRoute) {
                popUpTo<OrderReviewsRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnLiveTracking) {
            val trackingId = backStackEntry?.toRoute<LiveTrackingRoute>()?.orderId
            pendingAuthTarget = if (!trackingId.isNullOrBlank()) "live_tracking:$trackingId" else "orders"
            navController.navigate(SignInRoute) {
                popUpTo<LiveTrackingRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnWallet) {
            pendingAuthTarget = "wallet"
            navController.navigate(SignInRoute) {
                popUpTo<WalletRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnProfile) {
            pendingAuthTarget = "profile"
            navController.navigate(SignInRoute) {
                popUpTo<ProfileRoute> { inclusive = true }
                launchSingleTop = true
            }
        } else if (isOnTwoFactorSettings) {
            pendingAuthTarget = "two_factor_settings"
            navController.navigate(SignInRoute) {
                popUpTo<TwoFactorSettingsRoute> { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    fun navigateToWallet() {
        if (isSignedIn) {
            navController.navigate(WalletRoute) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "wallet"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    fun navigateToCheckout() {
        if (isSignedIn) {
            navController.navigate(CheckoutRoute) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "checkout"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    fun navigateToOrders() {
        if (isSignedIn) {
            navController.navigate(OrdersRoute) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "orders"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    fun navigateToOrderDetail(orderId: OrderId) {
        if (isSignedIn) {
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

    fun navigateToLiveTracking(orderId: OrderId) {
        if (isSignedIn) {
            navController.navigate(LiveTrackingRoute(orderId = orderId.value)) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "live_tracking:${orderId.value}"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    fun navigateToOrderReviews(orderId: OrderId) {
        if (isSignedIn) {
            navController.navigate(OrderReviewsRoute(orderId = orderId.value)) {
                launchSingleTop = true
            }
        } else {
            pendingAuthTarget = "order_reviews:${orderId.value}"
            navController.navigate(SignInRoute) {
                launchSingleTop = true
            }
        }
    }

    fun handleAuthenticated() {
        val target = pendingAuthTarget
        pendingAuthTarget = null
        navController.popBackStack<SignInRoute>(inclusive = true)
        when {
            target == "cart" -> navController.navigate(CartRoute) { launchSingleTop = true }
            target == "checkout" -> navController.navigate(CheckoutRoute) { launchSingleTop = true }
            target == "orders" -> navController.navigate(OrdersRoute) { launchSingleTop = true }
            target != null && target.startsWith("order_detail:") -> {
                val orderId = target.removePrefix("order_detail:")
                if (orderId.isNotBlank()) {
                    navController.navigate(OrderDetailRoute(orderId = orderId)) {
                        launchSingleTop = true
                    }
                }
            }
            target != null && target.startsWith("live_tracking:") -> {
                val orderId = target.removePrefix("live_tracking:")
                if (orderId.isNotBlank()) {
                    navController.navigate(LiveTrackingRoute(orderId = orderId)) {
                        launchSingleTop = true
                    }
                }
            }
            target != null && target.startsWith("order_reviews:") -> {
                val orderId = target.removePrefix("order_reviews:")
                if (orderId.isNotBlank()) {
                    navController.navigate(OrderReviewsRoute(orderId = orderId)) {
                        launchSingleTop = true
                    }
                }
            }
            target == "wallet" -> navController.navigate(WalletRoute) { launchSingleTop = true }
            target == "profile" -> navController.navigate(ProfileRoute) { launchSingleTop = true }
            target == "two_factor_settings" -> navController.navigate(TwoFactorSettingsRoute) {
                launchSingleTop = true
            }
            else -> Unit
        }
    }

    fun isTopLevelTab(destination: NavDestination?): Boolean {
        return destination != null && (destination.hasRoute<HomeRoute>() ||
                destination.hasRoute<SearchRoute>() ||
                destination.hasRoute<CartRoute>() ||
                destination.hasRoute<ProfileRoute>())
    }

    val easeOutCurve = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveEnterTransition(): EnterTransition {
        if (isTopLevelTab(initialState.destination) && isTopLevelTab(targetState.destination)) {
            return fadeIn(
                animationSpec = tween(
                    durationMillis = 120,
                    delayMillis = 40,
                    easing = easeOutCurve,
                ),
            )
        }
        return slideInHorizontally(
            animationSpec = tween(
                durationMillis = 220,
                easing = easeOutCurve,
            ),
            initialOffsetX = { fullWidth -> fullWidth / 6 },
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = 150,
                delayMillis = 30,
                easing = easeOutCurve,
            ),
        )
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveExitTransition(): ExitTransition {
        if (isTopLevelTab(initialState.destination) && isTopLevelTab(targetState.destination)) {
            return fadeOut(
                animationSpec = tween(
                    durationMillis = 60,
                    easing = easeOutCurve,
                ),
            )
        }
        return slideOutHorizontally(
            animationSpec = tween(
                durationMillis = 200,
                easing = easeOutCurve,
            ),
            targetOffsetX = { fullWidth -> -fullWidth / 12 },
        ) + fadeOut(
            animationSpec = tween(
                durationMillis = 80,
                easing = easeOutCurve,
            ),
        )
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.resolvePopEnterTransition(): EnterTransition {
        if (isTopLevelTab(initialState.destination) && isTopLevelTab(targetState.destination)) {
            return fadeIn(
                animationSpec = tween(
                    durationMillis = 120,
                    delayMillis = 40,
                    easing = easeOutCurve,
                ),
            )
        }
        return slideInHorizontally(
            animationSpec = tween(
                durationMillis = 210,
                easing = easeOutCurve,
            ),
            initialOffsetX = { fullWidth -> -fullWidth / 8 },
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = 150,
                delayMillis = 30,
                easing = easeOutCurve,
            ),
        )
    }

    fun AnimatedContentTransitionScope<NavBackStackEntry>.resolvePopExitTransition(): ExitTransition {
        if (isTopLevelTab(initialState.destination) && isTopLevelTab(targetState.destination)) {
            return fadeOut(
                animationSpec = tween(
                    durationMillis = 60,
                    easing = easeOutCurve,
                ),
            )
        }
        return slideOutHorizontally(
            animationSpec = tween(
                durationMillis = 190,
                easing = easeOutCurve,
            ),
            targetOffsetX = { fullWidth -> fullWidth / 6 },
        ) + fadeOut(
            animationSpec = tween(
                durationMillis = 80,
                easing = easeOutCurve,
            ),
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_kinetix_mark),
                                contentDescription = stringResource(R.string.brand_wordmark),
                                modifier = Modifier.size(26.dp),
                            )
                            Text(
                                text = stringResource(R.string.brand_wordmark),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    letterSpacing = 1.2.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (isTopLevelTab(currentDestination)) {
                            OutlinedButton(
                                onClick = { navigateToWallet() },
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_wallet),
                                    contentDescription = stringResource(R.string.nav_wallet),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.nav_wallet),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        } else if (navController.previousBackStackEntry != null) {
                            TextButton(
                                onClick = { navController.popBackStack() },
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_back),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    if (unfinishedTopUpCount > 0 && !isOnWallet) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.wallet_unfinished_root_banner),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KinetixPalette.WarningAmber,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )
                                TextButton(
                                    onClick = { navigateToWallet() },
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text(
                                        text = stringResource(R.string.wallet_unfinished_root_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    if (unfinishedCheckoutCount > 0 && !isOnCheckout) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.checkout_unfinished_root_banner),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KinetixPalette.WarningAmber,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )
                                TextButton(
                                    onClick = { navigateToCheckout() },
                                    shape = MaterialTheme.shapes.small,
                                ) {
                                    Text(
                                        text = stringResource(R.string.checkout_unfinished_root_action),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        },
        bottomBar = {
            val navItemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                unselectedIconColor = KinetixPalette.TextMuted,
                unselectedTextColor = KinetixPalette.TextMuted,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    NavigationBarItem(
                        selected = isOnHome,
                        colors = navItemColors,
                        onClick = {
                            navController.navigate(HomeRoute) {
                                popUpTo<HomeRoute> { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Home,
                                contentDescription = stringResource(R.string.nav_home),
                            )
                        },
                        label = { Text(text = stringResource(R.string.nav_home)) },
                    )
                    NavigationBarItem(
                        selected = isOnSearch,
                        colors = navItemColors,
                        onClick = {
                            navController.navigate(SearchRoute()) {
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.nav_search),
                            )
                        },
                        label = { Text(text = stringResource(R.string.nav_search)) },
                    )
                    NavigationBarItem(
                        selected = isOnCart,
                        colors = navItemColors,
                        onClick = {
                            if (isSignedIn) {
                                navController.navigate(CartRoute) {
                                    launchSingleTop = true
                                }
                            } else {
                                pendingAuthTarget = "cart"
                                navController.navigate(SignInRoute) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = stringResource(R.string.nav_cart),
                            )
                        },
                        label = { Text(text = stringResource(R.string.nav_cart)) },
                    )
                    NavigationBarItem(
                        selected = isOnProfileOrAuth,
                        colors = navItemColors,
                        onClick = {
                            if (isSignedIn) {
                                navController.navigate(ProfileRoute) {
                                    launchSingleTop = true
                                }
                            } else {
                                pendingAuthTarget = "profile"
                                navController.navigate(SignInRoute) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = if (isSignedIn) {
                                    stringResource(R.string.nav_profile)
                                } else {
                                    stringResource(R.string.nav_sign_in)
                                },
                            )
                        },
                        label = {
                            Text(
                                text = if (isSignedIn) {
                                    stringResource(R.string.nav_profile)
                                } else {
                                    stringResource(R.string.nav_sign_in)
                                }
                            )
                        },
                    )
                }
            }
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
                enterTransition = { resolveEnterTransition() },
                exitTransition = { resolveExitTransition() },
                popEnterTransition = { resolvePopEnterTransition() },
                popExitTransition = { resolvePopExitTransition() },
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
                            navController.navigate(SignInRoute) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable<CartRoute> {
                    when (sessionState) {
                        is SessionRestoring -> {
                            CartSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "cart"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

                        is SessionSignedIn -> {
                            val cartViewModel: CartViewModel = hiltViewModel()
                            val lifecycleOwner = LocalLifecycleOwner.current
                            var skippedInitialResume by rememberSaveable { mutableStateOf(false) }
                            DisposableEffect(lifecycleOwner, cartViewModel) {
                                val observer = LifecycleEventObserver { _, event ->
                                    if (event == Lifecycle.Event.ON_RESUME) {
                                        if (skippedInitialResume) {
                                            cartViewModel.refresh()
                                        } else {
                                            skippedInitialResume = true
                                        }
                                    }
                                }
                                lifecycleOwner.lifecycle.addObserver(observer)
                                onDispose {
                                    lifecycleOwner.lifecycle.removeObserver(observer)
                                }
                            }
                            CartScreen(
                                viewModel = cartViewModel,
                                onNavigateToWallet = { navigateToWallet() },
                                onProceedToCheckout = { navigateToCheckout() },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<CheckoutRoute> {
                    when (sessionState) {
                        is SessionRestoring -> {
                            CheckoutSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "checkout"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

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
                                onBackToCart = {
                                    navController.popBackStack()
                                },
                                onContinueShopping = {
                                    navController.navigate(HomeRoute) {
                                        popUpTo<HomeRoute> { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<OrdersRoute> {
                    when (sessionState) {
                        is SessionRestoring -> {
                            OrdersSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "orders"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

                        is SessionSignedIn -> {
                            val ordersViewModel: OrdersViewModel = hiltViewModel()
                            OrdersScreen(
                                viewModel = ordersViewModel,
                                onSelectOrder = { orderId ->
                                    navigateToOrderDetail(orderId)
                                },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<OrderDetailRoute> { entry ->
                    when (sessionState) {
                        is SessionRestoring -> {
                            OrderDetailSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        val detailId = entry.toRoute<OrderDetailRoute>().orderId
                                        pendingAuthTarget = "order_detail:$detailId"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

                        is SessionSignedIn -> {
                            val orderDetailViewModel: OrderDetailViewModel = hiltViewModel()
                            OrderDetailScreen(
                                viewModel = orderDetailViewModel,
                                onTrackDelivery = { orderId ->
                                    navigateToLiveTracking(orderId)
                                },
                                onReviewOrder = { orderId ->
                                    navigateToOrderReviews(orderId)
                                },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<OrderReviewsRoute> { entry ->
                    when (sessionState) {
                        is SessionRestoring -> {
                            OrderReviewsSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        val reviewOrderId = entry.toRoute<OrderReviewsRoute>().orderId
                                        pendingAuthTarget = "order_reviews:$reviewOrderId"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

                        is SessionSignedIn -> {
                            val orderReviewsViewModel: OrderReviewsViewModel = hiltViewModel()
                            OrderReviewsScreen(
                                viewModel = orderReviewsViewModel,
                                onBackToOrder = {
                                    navController.popBackStack()
                                },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<LiveTrackingRoute> { entry ->
                    when (sessionState) {
                        is SessionRestoring -> {
                            LiveTrackingSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        val trackingId = entry.toRoute<LiveTrackingRoute>().orderId
                                        pendingAuthTarget = "live_tracking:$trackingId"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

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
                                onBackToOrder = {
                                    navController.popBackStack()
                                },
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<WalletRoute> {
                    when (sessionState) {
                        is SessionRestoring -> {
                            WalletSkeleton(
                                modifier = Modifier.padding(16.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "wallet"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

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
                            WalletScreen(
                                viewModel = walletViewModel,
                            )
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
                                navController.navigate(TwoFactorVerifyRoute) {
                                    launchSingleTop = true
                                }
                                signInViewModel.consumeNavigationEvent()
                            }
                            else -> Unit
                        }
                    }
                    SignInScreen(
                        viewModel = signInViewModel,
                        onNavigateToRegister = {
                            navController.navigate(RegisterRoute) {
                                launchSingleTop = true
                            }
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
                    TwoFactorVerifyScreen(
                        viewModel = twoFactorVerifyViewModel,
                    )
                }
                composable<TwoFactorSettingsRoute> {
                    when (sessionState) {
                        is SessionRestoring -> {
                            ProfileSkeleton(
                                modifier = Modifier.padding(20.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "two_factor_settings"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

                        is SessionSignedIn -> {
                            val settingsViewModel: TwoFactorSettingsViewModel = hiltViewModel()
                            TwoFactorSettingsScreen(
                                viewModel = settingsViewModel,
                            )
                        }

                        is SessionSignedOut -> Unit
                    }
                }
                composable<ProfileRoute> {
                    when (val state = sessionState) {
                        is SessionRestoring -> {
                            ProfileSkeleton(
                                modifier = Modifier.padding(20.dp),
                            )
                        }

                        is SessionUnreadable -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.session_unreadable_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = {
                                        pendingAuthTarget = "profile"
                                        navController.navigate(SignInRoute) {
                                            launchSingleTop = true
                                        }
                                    },
                                ) {
                                    Text(text = stringResource(R.string.session_unreadable_sign_in_action))
                                }
                            }
                        }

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
