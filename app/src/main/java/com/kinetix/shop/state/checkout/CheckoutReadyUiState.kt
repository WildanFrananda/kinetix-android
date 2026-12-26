package com.kinetix.shop.state.checkout

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.wallet.CustomerWallet

data class CheckoutReadyUiState(
    val cart: Cart,
    val wallet: CustomerWallet?,
    val walletUnavailable: Boolean = false,
    val confirmedProfile: DeliveryProfile?,
    val unfinishedAttempt: UnfinishedCheckoutAttempt?,
    val isCheckoutEnabled: Boolean,
    val isWalletTopUpEnabled: Boolean,
    val isSubmitting: Boolean = false,
    val isRefreshing: Boolean = false,
    val actionFailure: Failure? = null,
    val ledgerUnavailableFailure: Failure? = null,
    val availableTiersOverride: List<ShippingServiceTier> = emptyList(),
    val botChallengeUrl: String? = null,
    val waitingRoomStatus: WaitingRoomStatus? = null,
    val waitingRoomCountdownSeconds: Int? = null,
) : CheckoutUiState
