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
import androidx.navigation.compose.composable
import com.kinetix.shop.models.auth.SessionRestoring
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionSignedOut
import com.kinetix.shop.models.auth.SessionUnreadable
import com.kinetix.shop.routes.WalletRoute
import com.kinetix.shop.ui.components.WalletSkeleton
import com.kinetix.shop.ui.screens.wallet.WalletScreen
import com.kinetix.shop.viewmodels.wallet.WalletViewModel

object WalletNavGraph {
    fun register(
        builder: NavGraphBuilder,
        callbacks: RootNavCallbacks,
    ) {
        builder.composable<WalletRoute> {
            when (callbacks.sessionStateProvider()) {
                is SessionRestoring -> WalletSkeleton(modifier = Modifier.padding(16.dp))
                is SessionUnreadable -> SessionUnreadableBlock(
                    onSignInAgain = { callbacks.onRequireSignInForTarget("wallet") },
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
                            callbacks.onRefreshPendingTransactions()
                            walletLifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }
                    WalletScreen(
                        viewModel = walletViewModel,
                        onViewBalanceProof = {
                            callbacks.onNavigateToNotaryProofs("balance", null, null)
                        },
                    )
                }
                is SessionSignedOut -> Unit
            }
        }
    }
}
