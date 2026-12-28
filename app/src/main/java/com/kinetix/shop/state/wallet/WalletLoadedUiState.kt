package com.kinetix.shop.state.wallet

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TrackedTopUpItem

data class WalletLoadedUiState(
    val wallet: CustomerWallet,
    val policy: TopUpPolicy? = null,
    val policyUnavailableFailure: Failure? = null,
    val trackedTopUps: List<TrackedTopUpItem> = emptyList(),
    val topUpHistory: List<TopUpHistoryItem> = emptyList(),
    val historyPage: Int = 1,
    val hasMoreHistory: Boolean = false,
    val isLoadingMoreHistory: Boolean = false,
    val historyUnavailableFailure: Failure? = null,
    val isTopUpEnabled: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSubmitting: Boolean = false,
    val activeSubmissionKey: IdempotencyKey? = null,
    val checkingStatusKeys: Set<String> = emptySet(),
    val cancellingKeys: Set<String> = emptySet(),
    val ledgerUnavailableFailure: Failure? = null,
    val actionFailure: Failure? = null,
    val highlightedPendingReference: TopUpReference? = null,
) : WalletUiState {
    val unfinishedTopUps: List<TrackedTopUpItem> = trackedTopUps.filter { it.needsUserResolution }
    val activeAndRecentTopUps: List<TrackedTopUpItem> = trackedTopUps.filterNot { it.needsUserResolution }
    val activePendingCount: Int = trackedTopUps.count { it.isAwaitingSettlement }
    val visibleServerHistory: List<TopUpHistoryItem> = run {
        val trackedRefs = activeAndRecentTopUps.mapNotNull { it.referenceNumber?.value }.toSet()
        topUpHistory.filterNot { it.referenceNumber.value in trackedRefs }
    }
}
