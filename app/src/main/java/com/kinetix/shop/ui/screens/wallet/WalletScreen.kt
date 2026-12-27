package com.kinetix.shop.ui.screens.wallet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kinetix.shop.R
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.state.wallet.WalletBuyerOnlyUiState
import com.kinetix.shop.state.wallet.WalletErrorUiState
import com.kinetix.shop.state.wallet.WalletLoadedUiState
import com.kinetix.shop.state.wallet.WalletLoadingUiState
import com.kinetix.shop.ui.components.ErrorBannerBlock
import com.kinetix.shop.ui.components.WalletBalanceCard
import com.kinetix.shop.ui.components.WalletSkeleton
import com.kinetix.shop.ui.components.WalletTopUpComposerCard
import com.kinetix.shop.ui.components.WalletTrackedTopUpCard
import com.kinetix.shop.ui.components.WalletUnfinishedTopUpCard
import com.kinetix.shop.ui.theme.KinetixPalette
import com.kinetix.shop.viewmodels.wallet.WalletViewModel

@Composable
fun WalletScreen(
    viewModel: WalletViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var amountInput by rememberSaveable { mutableStateOf("") }
    var selectedMethodWire by rememberSaveable { mutableStateOf(TopUpPaymentMethod.MIDTRANS_VA.wireName) }
    var selectedBankWire by rememberSaveable { mutableStateOf(VirtualAccountBank.BCA.wireName) }

    val selectedMethod = TopUpPaymentMethod.fromWire(selectedMethodWire)
    val loaded = state as? WalletLoadedUiState
    val supportedBanks = loaded?.policy
        ?.methodPolicy(TopUpPaymentMethod.MIDTRANS_VA)
        ?.supportedBanks
        ?.takeIf { it.isNotEmpty() }
        ?: VirtualAccountBank.entries
    val selectedBank = VirtualAccountBank.fromWire(selectedBankWire)
        ?.takeIf { it in supportedBanks }
        ?: supportedBanks.first()

    val highlightedReference = loaded?.highlightedPendingReference

    LaunchedEffect(highlightedReference) {
        if (highlightedReference != null) {
            val unfinishedCount = loaded.trackedTopUps.count { it.needsUserResolution }
            val trackedOnly = loaded.trackedTopUps.filterNot { it.needsUserResolution }
            val targetIdx = trackedOnly.indexOfFirst { it.referenceNumber == highlightedReference }
            if (targetIdx >= 0) {
                val baseOffset = 1 +
                    (if (loaded.policyUnavailableFailure != null) 1 else 0) +
                    (if (loaded.ledgerUnavailableFailure != null) 1 else 0) +
                    (if (loaded.actionFailure != null) 1 else 0) +
                    unfinishedCount
                listState.animateScrollToItem(baseOffset + targetIdx)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.wallet_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (state !is WalletBuyerOnlyUiState && state !is WalletLoadingUiState) {
                TextButton(
                    enabled = loaded?.isRefreshing != true,
                    shape = MaterialTheme.shapes.small,
                    onClick = { viewModel.refresh() },
                ) {
                    Text(
                        text = stringResource(R.string.wallet_refresh),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        when (val current = state) {
            is WalletLoadingUiState -> {
                WalletSkeleton(
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is WalletBuyerOnlyUiState -> {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.wallet_buyer_only_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.wallet_buyer_only_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = KinetixPalette.TextSecondary,
                        )
                    }
                }
            }

            is WalletErrorUiState -> {
                ErrorBannerBlock(
                    failure = current.failure,
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            is WalletLoadedUiState -> {
                val unfinishedItems = current.trackedTopUps.filter { it.needsUserResolution }
                val trackedItems = current.trackedTopUps.filterNot { it.needsUserResolution }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "wallet_balance") {
                        WalletBalanceCard(
                            wallet = current.wallet,
                        )
                    }

                    val policyFailure = current.policyUnavailableFailure
                    if (policyFailure != null) {
                        item(key = "wallet_policy_error") {
                            ErrorBannerBlock(
                                failure = policyFailure,
                                onRetry = { viewModel.refresh() },
                            )
                        }
                    }

                    val ledgerFailure = current.ledgerUnavailableFailure
                    if (ledgerFailure != null) {
                        item(key = "wallet_ledger_error") {
                            ErrorBannerBlock(
                                failure = ledgerFailure,
                                onRetry = { viewModel.refresh() },
                            )
                        }
                    }

                    val actionFailure = current.actionFailure
                    if (actionFailure != null) {
                        item(key = "wallet_action_error") {
                            ErrorBannerBlock(
                                failure = actionFailure,
                                onRetry = null,
                            )
                        }
                    }

                    items(
                        items = unfinishedItems,
                        key = { "unfinished_${it.trackingKey}" },
                    ) { unfinished ->
                        val key = unfinished.idempotencyKey
                        if (key != null) {
                            WalletUnfinishedTopUpCard(
                                item = unfinished,
                                isBusy = current.isSubmitting,
                                onFinish = {
                                    viewModel.retryPendingTopUp(key)
                                },
                                onDismiss = {
                                    viewModel.dismissPendingTopUp(key)
                                },
                            )
                        }
                    }

                    items(
                        items = trackedItems,
                        key = { "tracked_${it.trackingKey}" },
                    ) { tracked ->
                        val ref = tracked.referenceNumber
                        WalletTrackedTopUpCard(
                            item = tracked,
                            isHighlighted = ref != null && ref == current.highlightedPendingReference,
                            isCheckingStatus = tracked.trackingKey in current.checkingStatusKeys,
                            isCancelling = tracked.trackingKey in current.cancellingKeys,
                            onCheckStatus = {
                                if (ref != null) {
                                    viewModel.checkTopUpStatus(
                                        trackingKey = tracked.trackingKey,
                                        idempotencyKey = tracked.idempotencyKey,
                                        referenceNumber = ref,
                                    )
                                }
                            },
                            onCancelTopUp = {
                                if (ref != null) {
                                    viewModel.cancelTopUp(
                                        trackingKey = tracked.trackingKey,
                                        idempotencyKey = tracked.idempotencyKey,
                                        referenceNumber = ref,
                                    )
                                }
                            },
                        )
                    }

                    item(key = "wallet_composer") {
                        WalletTopUpComposerCard(
                            amountInput = amountInput,
                            selectedMethod = selectedMethod,
                            selectedBank = selectedBank,
                            policy = current.policy,
                            activePendingCount = current.trackedTopUps.count { it.isAwaitingSettlement },
                            isTopUpEnabled = current.isTopUpEnabled,
                            isLedgerAvailable = current.ledgerUnavailableFailure == null,
                            isSubmitting = current.isSubmitting,
                            onAmountChanged = { updated ->
                                amountInput = updated
                                viewModel.clearActionFailure()
                            },
                            onSelectPresetAmount = { preset ->
                                amountInput = preset.toString()
                                viewModel.clearActionFailure()
                            },
                            onSelectMethod = { method ->
                                selectedMethodWire = method.wireName
                                viewModel.clearActionFailure()
                            },
                            onSelectBank = { bank ->
                                selectedBankWire = bank.wireName
                                viewModel.clearActionFailure()
                            },
                            onSubmit = {
                                viewModel.createTopUp(
                                    rawAmount = amountInput,
                                    paymentMethod = selectedMethod,
                                    bank = if (selectedMethod == TopUpPaymentMethod.MIDTRANS_VA) {
                                        selectedBank
                                    } else {
                                        null
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}
