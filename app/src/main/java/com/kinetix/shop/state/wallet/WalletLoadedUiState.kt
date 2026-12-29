package com.kinetix.shop.state.wallet

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList

data class WalletLoadedUiState(
    val wallet: CustomerWallet,
    val policy: TopUpPolicy? = null,
    val policyUnavailableFailure: Failure? = null,
    val trackedTopUps: ImmutableList<TrackedTopUpItem> = persistentListOf(),
    val topUpHistory: ImmutableList<TopUpHistoryItem> = persistentListOf(),
    val historyPage: Int = 1,
    val hasMoreHistory: Boolean = false,
    val isLoadingMoreHistory: Boolean = false,
    val historyUnavailableFailure: Failure? = null,
    val isTopUpEnabled: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSubmitting: Boolean = false,
    val activeSubmissionKey: IdempotencyKey? = null,
    val checkingStatusKeys: ImmutableSet<String> = persistentSetOf(),
    val cancellingKeys: ImmutableSet<String> = persistentSetOf(),
    val ledgerUnavailableFailure: Failure? = null,
    val actionFailure: Failure? = null,
    val highlightedPendingReference: TopUpReference? = null,
    val amountInput: String = "",
    val selectedMethod: TopUpPaymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
    val selectedBank: VirtualAccountBank = VirtualAccountBank.BCA,
) : WalletUiState {
    val unfinishedTopUps: ImmutableList<TrackedTopUpItem> =
        trackedTopUps.filter { it.needsUserResolution }.toImmutableList()
    val activeAndRecentTopUps: ImmutableList<TrackedTopUpItem> =
        trackedTopUps.filterNot { it.needsUserResolution }.toImmutableList()
    val activePendingCount: Int = trackedTopUps.count { it.isAwaitingSettlement }
    val visibleServerHistory: ImmutableList<TopUpHistoryItem> = run {
        val trackedRefs = activeAndRecentTopUps.mapNotNull { it.referenceNumber?.value }.toSet()
        topUpHistory.filterNot { it.referenceNumber.value in trackedRefs }.toImmutableList()
    }
    val resolvedSelectedBank: VirtualAccountBank = run {
        val supportedBanks = policy
            ?.methodPolicy(TopUpPaymentMethod.MIDTRANS_VA)
            ?.supportedBanks
            ?.takeIf { it.isNotEmpty() }
            ?: VirtualAccountBank.entries
        selectedBank.takeIf { it in supportedBanks } ?: supportedBanks.first()
    }
}
