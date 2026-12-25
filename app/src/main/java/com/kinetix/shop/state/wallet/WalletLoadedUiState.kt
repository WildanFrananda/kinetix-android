package com.kinetix.shop.state.wallet

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TrackedTopUpItem

data class WalletLoadedUiState(
    val wallet: CustomerWallet,
    val policy: TopUpPolicy? = null,
    val policyUnavailableFailure: Failure? = null,
    val trackedTopUps: List<TrackedTopUpItem> = emptyList(),
    val isTopUpEnabled: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSubmitting: Boolean = false,
    val activeSubmissionKey: IdempotencyKey? = null,
    val checkingStatusKeys: Set<String> = emptySet(),
    val cancellingKeys: Set<String> = emptySet(),
    val ledgerUnavailableFailure: Failure? = null,
    val actionFailure: Failure? = null,
    val highlightedPendingReference: TopUpReference? = null,
) : WalletUiState
