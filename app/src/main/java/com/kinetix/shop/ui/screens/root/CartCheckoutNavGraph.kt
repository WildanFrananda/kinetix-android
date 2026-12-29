package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.routes.CartRoute
import com.kinetix.shop.routes.CheckoutRoute
import com.kinetix.shop.routes.HomeRoute
import com.kinetix.shop.routes.OrderDetailRoute
import com.kinetix.shop.ui.components.CartSkeleton
import com.kinetix.shop.ui.components.CheckoutSkeleton
import com.kinetix.shop.ui.screens.cart.CartScreen
import com.kinetix.shop.ui.screens.checkout.CheckoutScreen
import com.kinetix.shop.viewmodels.cart.CartViewModel
import com.kinetix.shop.viewmodels.checkout.CheckoutViewModel

object CartCheckoutNavGraph {
    fun register(
        builder: NavGraphBuilder,
        navController: NavHostController,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<CartRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> CartSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("cart") },
                )
                is SessionSignedIn -> {
                    val cartViewModel: CartViewModel = hiltViewModel()
                    CartScreen(
                        viewModel = cartViewModel,
                        onProceedToCheckout = callbacks.onNavigateToCheckout,
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<CheckoutRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> CheckoutSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("checkout") },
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
                            callbacks.onRefreshPendingTransactions()
                            checkoutLifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }
                    CheckoutScreen(
                        viewModel = checkoutViewModel,
                        onNavigateToWallet = callbacks.onNavigateToWalletWithPrefill,
                        onViewOrder = { orderId ->
                            navController.navigate(OrderDetailRoute(orderId = orderId.value)) {
                                popUpTo<CheckoutRoute> { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onBackToCart = { navController.popBackStack() },
                        onContinueShopping = { callbacks.onNavigateTopLevelTab(HomeRoute) },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
    }
}
