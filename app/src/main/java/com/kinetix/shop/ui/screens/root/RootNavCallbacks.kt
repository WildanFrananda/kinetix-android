package com.kinetix.shop.ui.screens.root

import androidx.compose.runtime.Immutable
import com.kinetix.shop.models.auth.SessionState
import com.kinetix.shop.models.ids.OrderId

@Immutable
data class RootNavCallbacks(
    val sessionStateProvider: () -> SessionState,
    val isSignedInProvider: () -> Boolean,
    val onRequireSignInForTarget: (String) -> Unit,
    val onNavigateTopLevelTab: (Any) -> Unit,
    val onNavigateToWallet: () -> Unit,
    val onNavigateToWalletWithPrefill: (Long?) -> Unit,
    val onNavigateToCheckout: () -> Unit,
    val onNavigateToOrders: () -> Unit,
    val onNavigateToDeliveryAddress: () -> Unit,
    val onNavigateToOrderDetail: (OrderId) -> Unit,
    val onNavigateToLiveTracking: (OrderId) -> Unit,
    val onNavigateToOrderReviews: (OrderId) -> Unit,
    val onNavigateToNotaryProofs: (String, String?, String?) -> Unit,
    val onNavigateToNotificationSettings: () -> Unit,
    val onNavigateToChatInbox: () -> Unit,
    val onNavigateToChatThread: (String, String, String?, String, Boolean) -> Unit,
    val onNavigateToVoiceCall: (String, String, String, String, String, Boolean) -> Unit,
    val onAuthenticated: () -> Unit,
    val onRefreshPendingTransactions: () -> Unit,
    val onSignOut: () -> Unit,
)
