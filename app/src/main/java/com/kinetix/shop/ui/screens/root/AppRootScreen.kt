package com.kinetix.shop.ui.screens.root

import androidx.activity.compose.ReportDrawnWhen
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.routes.CartRoute
import com.kinetix.shop.routes.ChatInboxRoute
import com.kinetix.shop.routes.ChatThreadRoute
import com.kinetix.shop.routes.CheckoutRoute
import com.kinetix.shop.routes.DeliveryAddressRoute
import com.kinetix.shop.routes.HomeRoute
import com.kinetix.shop.routes.LiveTrackingRoute
import com.kinetix.shop.routes.NotaryProofsRoute
import com.kinetix.shop.routes.NotificationSettingsRoute
import com.kinetix.shop.routes.OrderDetailRoute
import com.kinetix.shop.routes.OrderReviewsRoute
import com.kinetix.shop.routes.OrdersRoute
import com.kinetix.shop.routes.ProfileRoute
import com.kinetix.shop.routes.SearchRoute
import com.kinetix.shop.routes.SignInRoute
import com.kinetix.shop.routes.TwoFactorSettingsRoute
import com.kinetix.shop.routes.VoiceCallRoute
import com.kinetix.shop.routes.WalletRoute
import com.kinetix.shop.ui.screens.config.ForceUpdateScreen
import com.kinetix.shop.viewmodels.root.AppRootViewModel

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
    val pendingIncomingCall by viewModel.pendingIncomingCall.collectAsStateWithLifecycle()
    var pendingAuthTarget by rememberSaveable { mutableStateOf<String?>(null) }

    ReportDrawnWhen {
        sessionState !is SessionRestoring
    }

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
    val isOnNotaryProofs = currentDestination?.hasRoute<NotaryProofsRoute>() == true
    val isOnNotificationSettings = currentDestination?.hasRoute<NotificationSettingsRoute>() == true
    val isOnChatInbox = currentDestination?.hasRoute<ChatInboxRoute>() == true
    val isOnChatThread = currentDestination?.hasRoute<ChatThreadRoute>() == true
    val isOnVoiceCall = currentDestination?.hasRoute<VoiceCallRoute>() == true
    val isOnTopLevel = AppRootTransitions.isTopLevelDestination(currentDestination)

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

    LaunchedEffect(pendingIncomingCall, sessionState) {
        val incoming = pendingIncomingCall ?: return@LaunchedEffect
        if (sessionState is SessionRestoring) {
            return@LaunchedEffect
        }
        viewModel.consumePendingIncomingCall()
        val route = VoiceCallRoute(
            conversationId = incoming.conversationId.value,
            callId = incoming.callId.value,
            counterpartPrincipalId = incoming.callerPrincipalId.value,
            orderNumber = incoming.orderNumber.value,
            counterpartRole = "PARTICIPANT",
            isIncoming = true,
        )
        if (sessionState is SessionSignedIn) {
            navController.navigate(route) {
                launchSingleTop = true
            }
        } else {
            val encoded = listOf(
                route.conversationId,
                route.callId,
                route.counterpartPrincipalId,
                route.orderNumber,
                route.counterpartRole,
                "true",
            ).joinToString("|")
            pendingAuthTarget = "voice_call:$encoded"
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
                val prefillAmount = backStackEntry?.toRoute<WalletRoute>()?.prefillAmountRupiah ?: 0L
                pendingAuthTarget = if (prefillAmount > 0L) "wallet:$prefillAmount" else "wallet"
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
            isOnNotaryProofs -> {
                val route = backStackEntry?.toRoute<NotaryProofsRoute>()
                val tab = route?.initialTab ?: "balance"
                val ref = when (tab) {
                    "orders" -> route?.orderNumber.orEmpty()
                    "reviews" -> route?.reviewId.orEmpty()
                    else -> ""
                }
                pendingAuthTarget = if (ref.isNotEmpty()) {
                    "notary_proofs:$tab:$ref"
                } else {
                    "notary_proofs:$tab"
                }
                navController.navigate(SignInRoute) {
                    popUpTo<NotaryProofsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnNotificationSettings -> {
                pendingAuthTarget = "notification_settings"
                navController.navigate(SignInRoute) {
                    popUpTo<NotificationSettingsRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnChatInbox -> {
                pendingAuthTarget = "chat_inbox"
                navController.navigate(SignInRoute) {
                    popUpTo<ChatInboxRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnChatThread -> {
                val route = backStackEntry?.toRoute<ChatThreadRoute>()
                val encoded = if (route != null) {
                    listOf(
                        route.conversationId,
                        route.counterpartPrincipalId,
                        route.orderNumber.orEmpty(),
                        route.counterpartRole,
                    ).joinToString("|")
                } else {
                    ""
                }
                pendingAuthTarget = if (encoded.isNotBlank()) "chat_thread:$encoded" else "chat_inbox"
                navController.navigate(SignInRoute) {
                    popUpTo<ChatThreadRoute> { inclusive = true }
                    launchSingleTop = true
                }
            }
            isOnVoiceCall -> {
                val route = backStackEntry?.toRoute<VoiceCallRoute>()
                val encoded = if (route != null) {
                    listOf(
                        route.conversationId,
                        route.callId,
                        route.counterpartPrincipalId,
                        route.orderNumber,
                        route.counterpartRole,
                        route.isIncoming.toString(),
                    ).joinToString("|")
                } else {
                    ""
                }
                pendingAuthTarget = if (encoded.isNotBlank()) "voice_call:$encoded" else "chat_inbox"
                navController.navigate(SignInRoute) {
                    popUpTo<VoiceCallRoute> { inclusive = true }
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

    fun requireSignInForTarget(target: String) {
        pendingAuthTarget = target
        navController.navigate(SignInRoute) { launchSingleTop = true }
    }

    fun navigateAuthenticated(
        target: String,
        route: Any,
    ) {
        if (sessionState is SessionSignedIn) {
            navController.navigate(route) { launchSingleTop = true }
        } else {
            requireSignInForTarget(target)
        }
    }

    fun navigateAuthenticatedTab(
        target: String,
        route: Any,
    ) {
        if (sessionState is SessionSignedIn) {
            navigateTopLevelTab(route)
        } else {
            requireSignInForTarget(target)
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
            target == "wallet" -> navController.navigate(WalletRoute()) { launchSingleTop = true }
            target != null && target.startsWith("wallet:") -> {
                val prefillAmount = target.removePrefix("wallet:").toLongOrNull()?.takeIf { it > 0L } ?: 0L
                navController.navigate(WalletRoute(prefillAmountRupiah = prefillAmount)) {
                    launchSingleTop = true
                }
            }
            target == "profile" -> navigateTopLevelTab(ProfileRoute)
            target == "two_factor_settings" -> navController.navigate(TwoFactorSettingsRoute) {
                launchSingleTop = true
            }
            target == "notification_settings" -> navController.navigate(NotificationSettingsRoute) {
                launchSingleTop = true
            }
            target == "chat_inbox" -> navController.navigate(ChatInboxRoute) {
                launchSingleTop = true
            }
            target != null && target.startsWith("chat_thread:") -> {
                val parts = target.removePrefix("chat_thread:").split("|")
                val convId = parts.getOrNull(0).orEmpty()
                val counterpart = parts.getOrNull(1).orEmpty()
                val orderNumber = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                val role = parts.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "PARTICIPANT"
                navController.navigate(
                    ChatThreadRoute(
                        conversationId = convId,
                        counterpartPrincipalId = counterpart,
                        orderNumber = orderNumber,
                        counterpartRole = role,
                    ),
                ) {
                    launchSingleTop = true
                }
            }
            target != null && target.startsWith("voice_call:") -> {
                val parts = target.removePrefix("voice_call:").split("|")
                navController.navigate(
                    VoiceCallRoute(
                        conversationId = parts.getOrNull(0).orEmpty(),
                        callId = parts.getOrNull(1).orEmpty(),
                        counterpartPrincipalId = parts.getOrNull(2).orEmpty(),
                        orderNumber = parts.getOrNull(3).orEmpty(),
                        counterpartRole = parts.getOrNull(4)?.takeIf { it.isNotBlank() } ?: "PARTICIPANT",
                        isIncoming = parts.getOrNull(5) == "true",
                    ),
                ) {
                    launchSingleTop = true
                }
            }
            target != null && target.startsWith("notary_proofs:") -> {
                val payload = target.removePrefix("notary_proofs:")
                val tab = payload.substringBefore(":")
                val ref = payload.substringAfter(":", missingDelimiterValue = "").takeIf { it.isNotBlank() }
                val route = NotaryProofsRoute(
                    initialTab = tab.ifBlank { "balance" },
                    orderNumber = if (tab == "orders") ref else null,
                    reviewId = if (tab == "reviews") ref else null,
                )
                navController.navigate(route) { launchSingleTop = true }
            }
            else -> Unit
        }
    }

    val navCallbacks = remember(navController, viewModel) {
        RootNavCallbacks(
            sessionStateProvider = { sessionState },
            isSignedInProvider = { sessionState is SessionSignedIn },
            onRequireSignInForTarget = { target -> requireSignInForTarget(target) },
            onNavigateTopLevelTab = { route -> navigateTopLevelTab(route) },
            onNavigateToWallet = { navigateAuthenticated("wallet", WalletRoute()) },
            onNavigateToWalletWithPrefill = { prefillRupiah ->
                val normalized = prefillRupiah?.takeIf { it > 0L } ?: 0L
                val authTarget = if (normalized > 0L) "wallet:$normalized" else "wallet"
                navigateAuthenticated(authTarget, WalletRoute(prefillAmountRupiah = normalized))
            },
            onNavigateToCheckout = { navigateAuthenticated("checkout", CheckoutRoute) },
            onNavigateToOrders = { navigateAuthenticated("orders", OrdersRoute) },
            onNavigateToDeliveryAddress = { navigateAuthenticated("delivery_address", DeliveryAddressRoute) },
            onNavigateToOrderDetail = { orderId: OrderId ->
                navigateAuthenticated("order_detail:${orderId.value}", OrderDetailRoute(orderId = orderId.value))
            },
            onNavigateToLiveTracking = { orderId: OrderId ->
                navigateAuthenticated("live_tracking:${orderId.value}", LiveTrackingRoute(orderId = orderId.value))
            },
            onNavigateToOrderReviews = { orderId: OrderId ->
                navigateAuthenticated("order_reviews:${orderId.value}", OrderReviewsRoute(orderId = orderId.value))
            },
            onNavigateToNotaryProofs = { tab: String, orderNumber: String?, reviewId: String? ->
                val ref = when (tab) {
                    "orders" -> orderNumber.orEmpty()
                    "reviews" -> reviewId.orEmpty()
                    else -> ""
                }
                val authTarget = if (ref.isNotEmpty()) {
                    "notary_proofs:$tab:$ref"
                } else {
                    "notary_proofs:$tab"
                }
                navigateAuthenticated(
                    authTarget,
                    NotaryProofsRoute(
                        initialTab = tab,
                        orderNumber = orderNumber,
                        reviewId = reviewId,
                    ),
                )
            },
            onNavigateToNotificationSettings = {
                navigateAuthenticated("notification_settings", NotificationSettingsRoute)
            },
            onNavigateToChatInbox = {
                navigateAuthenticated("chat_inbox", ChatInboxRoute)
            },
            onNavigateToChatThread = { convId, counterpart, orderNumber, role, online ->
                val encoded = listOf(
                    convId,
                    counterpart,
                    orderNumber.orEmpty(),
                    role,
                ).joinToString("|")
                navigateAuthenticated(
                    "chat_thread:$encoded",
                    ChatThreadRoute(
                        conversationId = convId,
                        counterpartPrincipalId = counterpart,
                        orderNumber = orderNumber,
                        counterpartRole = role,
                        counterpartOnline = online,
                    ),
                )
            },
            onNavigateToVoiceCall = { convId, callId, counterpart, orderNumber, role, isIncoming ->
                val encoded = listOf(
                    convId,
                    callId,
                    counterpart,
                    orderNumber,
                    role,
                    isIncoming.toString(),
                ).joinToString("|")
                navigateAuthenticated(
                    "voice_call:$encoded",
                    VoiceCallRoute(
                        conversationId = convId,
                        callId = callId,
                        counterpartPrincipalId = counterpart,
                        orderNumber = orderNumber,
                        counterpartRole = role,
                        isIncoming = isIncoming,
                    ),
                )
            },
            onAuthenticated = { handleAuthenticated() },
            onRefreshPendingTransactions = { viewModel.refreshPendingTransactions() },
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

    val subScreenTitle = AppRootTransitions.resolveSubScreenTitle(currentDestination)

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
                onNavigateToWallet = navCallbacks.onNavigateToWallet,
                onNavigateToCheckout = navCallbacks.onNavigateToCheckout,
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
                    onSelectCart = { navigateAuthenticatedTab("cart", CartRoute) },
                    onSelectProfile = { navigateAuthenticatedTab("profile", ProfileRoute) },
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
                    onSelectCart = { navigateAuthenticatedTab("cart", CartRoute) },
                    onSelectProfile = { navigateAuthenticatedTab("profile", ProfileRoute) },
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
                    enterTransition = { AppRootTransitions.enterTransition(this) },
                    exitTransition = { AppRootTransitions.exitTransition(this) },
                    popEnterTransition = { AppRootTransitions.popEnterTransition(this) },
                    popExitTransition = { AppRootTransitions.popExitTransition(this) },
                ) {
                    CatalogNavGraph.register(
                        builder = this,
                        navController = navController,
                        callbacks = navCallbacks,
                    )
                    CartCheckoutNavGraph.register(
                        builder = this,
                        navController = navController,
                        callbacks = navCallbacks,
                    )
                    OrdersNavGraph.register(
                        builder = this,
                        navController = navController,
                        callbacks = navCallbacks,
                    )
                    WalletNavGraph.register(
                        builder = this,
                        callbacks = navCallbacks,
                    )
                    AccountAuthNavGraph.register(
                        builder = this,
                        navController = navController,
                        callbacks = navCallbacks,
                    )
                    ChatNavGraph.register(
                        builder = this,
                        navController = navController,
                        callbacks = navCallbacks,
                    )
                }
            }
        }
    }
}
