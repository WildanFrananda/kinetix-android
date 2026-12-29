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
import androidx.navigation.toRoute
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.routes.LiveTrackingRoute
import com.kinetix.shop.routes.OrderDetailRoute
import com.kinetix.shop.routes.OrderReviewsRoute
import com.kinetix.shop.routes.OrdersRoute
import com.kinetix.shop.ui.components.LiveTrackingSkeleton
import com.kinetix.shop.ui.components.OrderDetailSkeleton
import com.kinetix.shop.ui.components.OrderReviewsSkeleton
import com.kinetix.shop.ui.components.OrdersSkeleton
import com.kinetix.shop.ui.screens.order.OrderDetailScreen
import com.kinetix.shop.ui.screens.order.OrdersScreen
import com.kinetix.shop.ui.screens.review.OrderReviewsScreen
import com.kinetix.shop.ui.screens.tracking.LiveTrackingScreen
import com.kinetix.shop.viewmodels.order.OrderDetailViewModel
import com.kinetix.shop.viewmodels.order.OrdersViewModel
import com.kinetix.shop.viewmodels.review.OrderReviewsViewModel
import com.kinetix.shop.viewmodels.tracking.LiveTrackingViewModel

object OrdersNavGraph {
    fun register(
        builder: NavGraphBuilder,
        navController: NavHostController,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<OrdersRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> OrdersSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("orders") },
                )
                is SessionSignedIn -> {
                    val ordersViewModel: OrdersViewModel = hiltViewModel()
                    OrdersScreen(
                        viewModel = ordersViewModel,
                        onSelectOrder = callbacks.onNavigateToOrderDetail,
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<OrderDetailRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> OrderDetailSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val detailId = entry.toRoute<OrderDetailRoute>().orderId
                        callbacks.onRequireSignInForTarget("order_detail:$detailId")
                    },
                )
                is SessionSignedIn -> {
                    val orderDetailViewModel: OrderDetailViewModel = hiltViewModel()
                    OrderDetailScreen(
                        viewModel = orderDetailViewModel,
                        onTrackDelivery = callbacks.onNavigateToLiveTracking,
                        onReviewOrder = callbacks.onNavigateToOrderReviews,
                        onViewOrderProof = { orderNumber ->
                            callbacks.onNavigateToNotaryProofs("orders", orderNumber, null)
                        },
                        onChatSeller = { merchantPrincipalId, orderNumber ->
                            callbacks.onNavigateToChatThread(
                                "",
                                merchantPrincipalId.value,
                                orderNumber.value,
                                "SELLER",
                                false,
                            )
                        },
                        onChatCourier = { driverPrincipalId, orderNumber ->
                            callbacks.onNavigateToChatThread(
                                "",
                                driverPrincipalId.value,
                                orderNumber.value,
                                "COURIER",
                                false,
                            )
                        },
                        onCallSeller = { merchantPrincipalId, orderNumber ->
                            callbacks.onNavigateToVoiceCall(
                                "",
                                "",
                                merchantPrincipalId.value,
                                orderNumber.value,
                                "SELLER",
                                false,
                            )
                        },
                        onCallCourier = { driverPrincipalId, orderNumber ->
                            callbacks.onNavigateToVoiceCall(
                                "",
                                "",
                                driverPrincipalId.value,
                                orderNumber.value,
                                "COURIER",
                                false,
                            )
                        },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<OrderReviewsRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> OrderReviewsSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val reviewOrderId = entry.toRoute<OrderReviewsRoute>().orderId
                        callbacks.onRequireSignInForTarget("order_reviews:$reviewOrderId")
                    },
                )
                is SessionSignedIn -> {
                    val orderReviewsViewModel: OrderReviewsViewModel = hiltViewModel()
                    OrderReviewsScreen(
                        viewModel = orderReviewsViewModel,
                        onBackToOrder = { navController.popBackStack() },
                        onViewReviewProof = { reviewId ->
                            callbacks.onNavigateToNotaryProofs("reviews", null, reviewId)
                        },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<LiveTrackingRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> LiveTrackingSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val trackingId = entry.toRoute<LiveTrackingRoute>().orderId
                        callbacks.onRequireSignInForTarget("live_tracking:$trackingId")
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
    }
}
