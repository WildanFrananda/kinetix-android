package com.kinetix.shop.state.checkout

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.cart.Cart
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.models.wallet.CustomerWallet
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class CheckoutReadyUiState(
    val cart: Cart,
    val wallet: CustomerWallet?,
    val walletUnavailable: Boolean = false,
    val confirmedProfile: DeliveryProfile?,
    val unfinishedAttempt: UnfinishedCheckoutAttempt?,
    val isCheckoutEnabled: Boolean,
    val isWalletTopUpEnabled: Boolean,
    val recipientNameInput: String = "",
    val recipientPhoneInput: String = "",
    val shippingAddressInput: String = "",
    val selectedTier: ShippingServiceTier? = null,
    val voucherCodeInput: String = "",
    val voucherExcluded: Boolean = false,
    val hasEditedForm: Boolean = false,
    val quote: CheckoutQuote? = null,
    val isQuoting: Boolean = false,
    val quoteFailure: Failure? = null,
    val isSubmitting: Boolean = false,
    val isRefreshing: Boolean = false,
    val actionFailure: Failure? = null,
    val ledgerUnavailableFailure: Failure? = null,
    val availableTiersOverride: ImmutableList<ShippingServiceTier> = persistentListOf(),
    val botChallengeUrl: String? = null,
    val waitingRoomStatus: WaitingRoomStatus? = null,
    val waitingRoomCountdownSeconds: Int? = null,
) : CheckoutUiState {
    val isWalletSufficientForQuote: Boolean? = if (wallet != null && quote != null) {
        wallet.availableBalance >= quote.finalTotal
    } else {
        null
    }

    val walletShortfallRupiah: Long? = if (wallet != null) {
        val targetTotal = quote?.finalTotal ?: cart.subtotal
        val shortfall = targetTotal.subtract(wallet.availableBalance)
        if (shortfall > BigDecimal.ZERO) {
            shortfall.setScale(0, RoundingMode.CEILING).toLong().takeIf { it > 0L }
        } else {
            null
        }
    } else {
        null
    }
}
