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
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.kinetix.shop.R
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
import com.kinetix.shop.routes.ProductDetailRoute
import com.kinetix.shop.routes.ProfileRoute
import com.kinetix.shop.routes.RegisterRoute
import com.kinetix.shop.routes.SearchRoute
import com.kinetix.shop.routes.SignInRoute
import com.kinetix.shop.routes.TwoFactorSettingsRoute
import com.kinetix.shop.routes.TwoFactorVerifyRoute
import com.kinetix.shop.routes.VoiceCallRoute
import com.kinetix.shop.routes.WalletRoute

private val RootEaseOutCurve = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

object AppRootTransitions {
    fun isTopLevelDestination(
        destination: NavDestination?,
    ): Boolean {
        return destination != null && (
            destination.hasRoute<HomeRoute>() ||
                destination.hasRoute<SearchRoute>() ||
                destination.hasRoute<CartRoute>() ||
                destination.hasRoute<ProfileRoute>()
            )
    }

    @Composable
    fun resolveSubScreenTitle(
        destination: NavDestination?,
    ): String? {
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
            destination.hasRoute<NotaryProofsRoute>() -> stringResource(R.string.notary_title)
            destination.hasRoute<NotificationSettingsRoute>() -> stringResource(R.string.notification_settings_title)
            destination.hasRoute<ChatInboxRoute>() -> stringResource(R.string.chat_inbox_title)
            destination.hasRoute<ChatThreadRoute>() -> stringResource(R.string.chat_thread_title)
            destination.hasRoute<VoiceCallRoute>() -> stringResource(R.string.voice_call_title)
            destination.hasRoute<SignInRoute>() -> stringResource(R.string.sign_in_title)
            destination.hasRoute<RegisterRoute>() -> stringResource(R.string.register_title)
            destination.hasRoute<TwoFactorVerifyRoute>() -> stringResource(R.string.two_factor_verify_title)
            else -> null
        }
    }

    fun enterTransition(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
    ): EnterTransition {
        if (isTopLevelDestination(scope.initialState.destination) && isTopLevelDestination(scope.targetState.destination)) {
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

    fun exitTransition(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
    ): ExitTransition {
        if (isTopLevelDestination(scope.initialState.destination) && isTopLevelDestination(scope.targetState.destination)) {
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

    fun popEnterTransition(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
    ): EnterTransition {
        if (isTopLevelDestination(scope.initialState.destination) && isTopLevelDestination(scope.targetState.destination)) {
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

    fun popExitTransition(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
    ): ExitTransition {
        if (isTopLevelDestination(scope.initialState.destination) && isTopLevelDestination(scope.targetState.destination)) {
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
}
