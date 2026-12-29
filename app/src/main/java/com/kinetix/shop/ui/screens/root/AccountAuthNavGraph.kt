package com.kinetix.shop.ui.screens.root

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.routes.DeliveryAddressRoute
import com.kinetix.shop.routes.NotaryProofsRoute
import com.kinetix.shop.routes.NotificationSettingsRoute
import com.kinetix.shop.routes.ProfileRoute
import com.kinetix.shop.routes.RegisterRoute
import com.kinetix.shop.routes.SignInRoute
import com.kinetix.shop.routes.TwoFactorSettingsRoute
import com.kinetix.shop.routes.TwoFactorVerifyRoute
import com.kinetix.shop.state.common.FormAuthenticatedUiState
import com.kinetix.shop.state.common.FormChallengeExpiredUiState
import com.kinetix.shop.state.common.FormMfaChallengeUiState
import com.kinetix.shop.ui.components.NotaryProofsSkeleton
import com.kinetix.shop.ui.components.ProfileSkeleton
import com.kinetix.shop.ui.screens.auth.RegisterScreen
import com.kinetix.shop.ui.screens.auth.SignInScreen
import com.kinetix.shop.ui.screens.auth.TwoFactorSettingsScreen
import com.kinetix.shop.ui.screens.auth.TwoFactorVerifyScreen
import com.kinetix.shop.ui.screens.notary.NotaryProofsScreen
import com.kinetix.shop.ui.screens.notification.NotificationSettingsScreen
import com.kinetix.shop.ui.screens.profile.DeliveryAddressScreen
import com.kinetix.shop.ui.screens.profile.ProfileScreen
import com.kinetix.shop.viewmodels.auth.RegisterViewModel
import com.kinetix.shop.viewmodels.auth.SignInViewModel
import com.kinetix.shop.viewmodels.auth.TwoFactorSettingsViewModel
import com.kinetix.shop.viewmodels.auth.TwoFactorVerifyViewModel
import com.kinetix.shop.viewmodels.notary.NotaryProofsViewModel
import com.kinetix.shop.viewmodels.notification.NotificationSettingsViewModel
import com.kinetix.shop.viewmodels.profile.ProfileViewModel

object AccountAuthNavGraph {
    fun register(
        builder: NavGraphBuilder,
        navController: NavHostController,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<SignInRoute> {
            val signInViewModel: SignInViewModel = hiltViewModel()
            val signInState by signInViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(signInState) {
                when (signInState) {
                    is FormAuthenticatedUiState -> {
                        callbacks.onAuthenticated()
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
        builder.composable<RegisterRoute> {
            val registerViewModel: RegisterViewModel = hiltViewModel()
            val registerState by registerViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(registerState) {
                if (registerState is FormAuthenticatedUiState) {
                    callbacks.onAuthenticated()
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
        builder.composable<TwoFactorVerifyRoute> {
            val twoFactorVerifyViewModel: TwoFactorVerifyViewModel = hiltViewModel()
            val verifyState by twoFactorVerifyViewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(verifyState) {
                when (verifyState) {
                    is FormAuthenticatedUiState -> {
                        callbacks.onAuthenticated()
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
        builder.composable<TwoFactorSettingsRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("two_factor_settings") },
                )
                is SessionSignedIn -> {
                    val settingsViewModel: TwoFactorSettingsViewModel = hiltViewModel()
                    TwoFactorSettingsScreen(viewModel = settingsViewModel)
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<DeliveryAddressRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("delivery_address") },
                )
                is SessionSignedIn -> {
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    DeliveryAddressScreen(viewModel = profileViewModel)
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<NotaryProofsRoute> { entry ->
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> NotaryProofsSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = {
                        val route = entry.toRoute<NotaryProofsRoute>()
                        val ref = when (route.initialTab) {
                            "orders" -> route.orderNumber.orEmpty()
                            "reviews" -> route.reviewId.orEmpty()
                            else -> ""
                        }
                        val target = if (ref.isNotEmpty()) {
                            "notary_proofs:${route.initialTab}:$ref"
                        } else {
                            "notary_proofs:${route.initialTab}"
                        }
                        callbacks.onRequireSignInForTarget(target)
                    },
                )
                is SessionSignedIn -> {
                    val notaryViewModel: NotaryProofsViewModel = hiltViewModel()
                    val notificationSettingsViewModel: NotificationSettingsViewModel = hiltViewModel()
                    NotaryProofsScreen(
                        viewModel = notaryViewModel,
                        notificationSettingsViewModel = notificationSettingsViewModel,
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<NotificationSettingsRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("notification_settings") },
                )
                is SessionSignedIn -> {
                    val notificationViewModel: NotificationSettingsViewModel = hiltViewModel()
                    NotificationSettingsScreen(viewModel = notificationViewModel)
                }
                is SessionSignedOut -> Unit
            }
        }
        builder.composable<ProfileRoute> {
            when (val state = callbacks.sessionStateProvider()) {
                is SessionRestoring -> ProfileSkeleton(modifier = Modifier.padding(20.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("profile") },
                )
                is SessionSignedIn -> {
                    val activeSession = state.session
                    val profileViewModel: ProfileViewModel = hiltViewModel()
                    ProfileScreen(
                        email = activeSession.email,
                        accountId = activeSession.accountId.value,
                        principalId = activeSession.principalId.value,
                        viewModel = profileViewModel,
                        onNavigateToWallet = callbacks.onNavigateToWallet,
                        onNavigateToOrders = callbacks.onNavigateToOrders,
                        onNavigateToDeliveryAddress = callbacks.onNavigateToDeliveryAddress,
                        onNavigateToTwoFactorSettings = {
                            navController.navigate(TwoFactorSettingsRoute) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateToNotaryProofs = {
                            callbacks.onNavigateToNotaryProofs("balance", null, null)
                        },
                        onNavigateToNotificationSettings = callbacks.onNavigateToNotificationSettings,
                        onNavigateToMessages = callbacks.onNavigateToChatInbox,
                        onSignOut = callbacks.onSignOut,
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
    }
}
