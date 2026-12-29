package com.kinetix.shop.viewmodels.wallet

import android.annotation.SuppressLint
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.repositories.wallet.WalletRepository
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.state.wallet.WalletBuyerOnlyUiState
import com.kinetix.shop.state.wallet.WalletErrorUiState
import com.kinetix.shop.state.wallet.WalletLoadedUiState
import com.kinetix.shop.state.wallet.WalletLoadingUiState
import com.kinetix.shop.state.wallet.WalletUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@HiltViewModel
class WalletViewModel @Inject constructor(
    private val walletRepository: WalletRepository,
    private val featureFlagProvider: FeatureFlagProvider,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    @SuppressLint("VisibleForTests")
    constructor(
        walletRepository: WalletRepository,
        featureFlagProvider: FeatureFlagProvider,
    ) : this(
        walletRepository = walletRepository,
        featureFlagProvider = featureFlagProvider,
        savedStateHandle = SavedStateHandle(),
    )

    private val mutableState = MutableStateFlow<WalletUiState>(WalletLoadingUiState)
    val uiState: StateFlow<WalletUiState> = mutableState.asStateFlow()

    private var draftAmountInput: String = resolveInitialAmountInput(savedStateHandle)
    private var draftSelectedMethod: TopUpPaymentMethod = resolveInitialMethod(savedStateHandle)
    private var draftSelectedBank: VirtualAccountBank = resolveInitialBank(savedStateHandle)

    private var loadJob: Job? = null
    private var submitJob: Job? = null
    private var historyJob: Job? = null
    private var pollingJob: Job? = null
    private var isScreenStarted: Boolean = false
    private var hasStoppedSinceStart: Boolean = false
    private var stateGeneration: Long = 0L

    init {
        startLoad(showSkeleton = true)
    }

    fun onScreenStarted() {
        val returningFromBackground = hasStoppedSinceStart
        hasStoppedSinceStart = false
        isScreenStarted = true
        val current = mutableState.value as? WalletLoadedUiState
        if (current != null) {
            mutableState.value = current.copy(
                isTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
            )
            if (returningFromBackground) {
                startLoad(showSkeleton = false)
            } else {
                ensurePollingIfNeeded()
            }
        }
    }

    fun onScreenStopped() {
        isScreenStarted = false
        hasStoppedSinceStart = true
        pollingJob?.cancel()
        pollingJob = null
    }

    fun refresh() {
        val showSkeleton = mutableState.value !is WalletLoadedUiState
        startLoad(showSkeleton = showSkeleton)
    }

    fun clearActionFailure() {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (current.actionFailure != null) {
            mutableState.value = current.copy(actionFailure = null)
        }
    }

    fun onAmountChanged(
        updated: String,
    ) {
        val normalized = normalizeDraftAmount(updated)
        draftAmountInput = normalized
        savedStateHandle[KEY_DRAFT_AMOUNT] = normalized
        val current = mutableState.value as? WalletLoadedUiState ?: return
        mutableState.value = current.copy(
            amountInput = normalized,
            actionFailure = null,
        )
    }

    fun onSelectPresetAmount(
        presetAmountRupiah: Long,
    ) {
        if (presetAmountRupiah <= 0L) {
            return
        }
        onAmountChanged(presetAmountRupiah.toString())
    }

    fun prefillAmount(
        amountRupiah: Long,
    ) {
        if (amountRupiah <= 0L) {
            return
        }
        onAmountChanged(amountRupiah.toString())
    }

    fun onSelectMethod(
        method: TopUpPaymentMethod,
    ) {
        if (method == TopUpPaymentMethod.UNKNOWN) {
            return
        }
        draftSelectedMethod = method
        savedStateHandle[KEY_DRAFT_METHOD] = method.wireName
        val current = mutableState.value as? WalletLoadedUiState ?: return
        mutableState.value = current.copy(
            selectedMethod = method,
            actionFailure = null,
        )
    }

    fun onSelectBank(
        bank: VirtualAccountBank,
    ) {
        draftSelectedBank = bank
        savedStateHandle[KEY_DRAFT_BANK] = bank.wireName
        val current = mutableState.value as? WalletLoadedUiState ?: return
        mutableState.value = current.copy(
            selectedBank = bank,
            actionFailure = null,
        )
    }

    fun submitTopUp() {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        createTopUp(
            rawAmount = current.amountInput,
            paymentMethod = current.selectedMethod,
            bank = if (current.selectedMethod == TopUpPaymentMethod.MIDTRANS_VA) {
                current.resolvedSelectedBank
            } else {
                null
            },
        )
    }

    fun loadMoreTopUpHistory() {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (!current.hasMoreHistory || current.isLoadingMoreHistory || historyJob?.isActive == true) {
            return
        }
        val generation = stateGeneration
        val nextPage = current.historyPage + 1
        mutableState.value = current.copy(
            isLoadingMoreHistory = true,
            historyUnavailableFailure = null,
        )
        historyJob = viewModelScope.launch {
            val result = walletRepository.listTopUpHistory(
                page = nextPage,
                pageSize = HISTORY_PAGE_SIZE,
            )
            if (generation != stateGeneration) {
                return@launch
            }
            val latest = mutableState.value as? WalletLoadedUiState ?: return@launch
            when (result) {
                is Ok -> {
                    val page = result.value
                    val mergedHistory = mergeHistoryItems(latest.topUpHistory, page.items)
                    mutableState.value = latest.copy(
                        topUpHistory = mergedHistory,
                        historyPage = page.page,
                        hasMoreHistory = page.hasNextPage,
                        isLoadingMoreHistory = false,
                        historyUnavailableFailure = null,
                    )
                }

                is Err -> {
                    if (result.failure is ForbiddenFailure && result.failure.code == "CUSTOMER_ROLE_REQUIRED") {
                        onScreenStopped()
                        mutableState.value = WalletBuyerOnlyUiState
                        return@launch
                    }
                    mutableState.value = latest.copy(
                        isLoadingMoreHistory = false,
                        historyUnavailableFailure = result.failure,
                    )
                }
            }
        }
    }

    fun createTopUp(
        rawAmount: String,
        paymentMethod: TopUpPaymentMethod,
        bank: VirtualAccountBank?,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        val topUpEnabled = featureFlagProvider.isWalletTopUpEnabled()
        if (!topUpEnabled) {
            mutableState.value = current.copy(
                isTopUpEnabled = false,
            )
            return
        }
        if (submitJob?.isActive == true) {
            return
        }

        val parsedAmount = parseWholeRupiah(rawAmount)
        if (parsedAmount == null || parsedAmount <= 0L) {
            mutableState.value = current.copy(
                actionFailure = ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID),
            )
            return
        }

        val resolvedBank = if (paymentMethod == TopUpPaymentMethod.MIDTRANS_VA) {
            bank
        } else {
            null
        }
        if (paymentMethod == TopUpPaymentMethod.MIDTRANS_VA && resolvedBank == null) {
            mutableState.value = current.copy(
                actionFailure = ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_REQUIRED),
            )
            return
        }

        val livePolicy = current.policy
        if (livePolicy != null) {
            val amountDecimal = BigDecimal.valueOf(parsedAmount)
            val methodPolicy = livePolicy.methodPolicy(paymentMethod)
            if (methodPolicy != null && amountDecimal < methodPolicy.minimumAmount) {
                mutableState.value = current.copy(
                    actionFailure = TopUpLimitExceededFailure(
                        code = "TOP_UP_AMOUNT_BELOW_MINIMUM",
                        limitAmount = methodPolicy.minimumAmount.stripTrailingZeros().toPlainString(),
                    ),
                )
                return
            }
            if (amountDecimal.compareTo(livePolicy.maximumAmount) > 0) {
                mutableState.value = current.copy(
                    actionFailure = TopUpLimitExceededFailure(
                        code = "TOP_UP_AMOUNT_ABOVE_LIMIT",
                        limitAmount = livePolicy.maximumAmount.stripTrailingZeros().toPlainString(),
                    ),
                )
                return
            }
        }

        val generation = ++stateGeneration
        mutableState.value = current.copy(
            isSubmitting = true,
            activeSubmissionKey = null,
            actionFailure = null,
            highlightedPendingReference = null,
        )

        submitJob = viewModelScope.launch {
            val result = walletRepository.startTopUp(
                input = CreateTopUpInput(
                    amountRupiah = parsedAmount,
                    paymentMethod = paymentMethod,
                    bank = resolvedBank,
                ),
            )
            handleTopUpSubmissionResult(
                generation = generation,
                result = result,
            )
        }
    }

    fun retryPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (submitJob?.isActive == true) {
            return
        }

        val generation = ++stateGeneration
        mutableState.value = current.copy(
            isSubmitting = true,
            activeSubmissionKey = idempotencyKey,
            actionFailure = null,
            highlightedPendingReference = null,
        )

        submitJob = viewModelScope.launch {
            val result = walletRepository.retryPendingTopUp(idempotencyKey)
            handleTopUpSubmissionResult(
                generation = generation,
                result = result,
            )
        }
    }

    fun dismissPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (submitJob?.isActive == true) {
            return
        }

        val generation = ++stateGeneration
        mutableState.value = current.copy(
            isSubmitting = true,
            activeSubmissionKey = idempotencyKey,
            actionFailure = null,
        )

        submitJob = viewModelScope.launch {
            when (val result = walletRepository.dismissPendingTopUp(idempotencyKey)) {
                is Ok -> {
                    reloadTrackedTopUps(
                        generation = generation,
                        liveRecordOverride = null,
                        actionFailure = null,
                        highlightedPendingReference = null,
                    )
                }

                is Err -> {
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    val latest = mutableState.value as? WalletLoadedUiState ?: return@launch
                    mutableState.value = latest.copy(
                        isSubmitting = false,
                        activeSubmissionKey = null,
                        actionFailure = result.failure,
                    )
                }
            }
        }
    }

    fun checkTopUpStatus(
        trackingKey: String,
        idempotencyKey: IdempotencyKey?,
        referenceNumber: TopUpReference,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (trackingKey in current.checkingStatusKeys || trackingKey in current.cancellingKeys) {
            return
        }

        val generation = stateGeneration
        mutableState.value = current.copy(
            checkingStatusKeys = (current.checkingStatusKeys + trackingKey).toImmutableSet(),
            actionFailure = null,
        )

        viewModelScope.launch {
            val result = walletRepository.refreshTopUpStatus(
                referenceNumber = referenceNumber,
                idempotencyKey = idempotencyKey,
            )
            if (generation != stateGeneration) {
                return@launch
            }
            val latest = mutableState.value as? WalletLoadedUiState ?: return@launch
            val nextChecking = (latest.checkingStatusKeys - trackingKey).toImmutableSet()

            when (result) {
                is Ok -> {
                    val record = result.value
                    val updatedList = mergeLiveRecord(latest.trackedTopUps, trackingKey, record)
                    mutableState.value = latest.copy(
                        trackedTopUps = updatedList,
                        checkingStatusKeys = nextChecking,
                        actionFailure = null,
                    )
                    if (record.status == TopUpStatus.SUCCESS) {
                        refreshBalanceOnly(generation)
                    }
                    if (!record.status.shouldPoll) {
                        refreshPolicyOnly(generation)
                        refreshHistoryFirstPage(generation)
                    }
                    ensurePollingIfNeeded()
                }

                is Err -> {
                    val failure = result.failure
                    if (failure is ForbiddenFailure && failure.code == "CUSTOMER_ROLE_REQUIRED") {
                        onScreenStopped()
                        mutableState.value = WalletBuyerOnlyUiState
                        return@launch
                    }
                    if (failure is NotFoundFailure) {
                        reloadTrackedTopUps(
                            generation = generation,
                            liveRecordOverride = null,
                            actionFailure = failure,
                            highlightedPendingReference = null,
                        )
                        refreshPolicyOnly(generation)
                        return@launch
                    }
                    mutableState.value = latest.copy(
                        checkingStatusKeys = nextChecking,
                        actionFailure = failure,
                    )
                }
            }
        }
    }

    fun cancelTopUp(
        trackingKey: String,
        idempotencyKey: IdempotencyKey?,
        referenceNumber: TopUpReference,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        if (trackingKey in current.cancellingKeys || trackingKey in current.checkingStatusKeys) {
            return
        }

        val generation = stateGeneration
        mutableState.value = current.copy(
            cancellingKeys = (current.cancellingKeys + trackingKey).toImmutableSet(),
            actionFailure = null,
        )

        viewModelScope.launch {
            val result = walletRepository.cancelTopUp(
                referenceNumber = referenceNumber,
                idempotencyKey = idempotencyKey,
            )
            if (generation != stateGeneration) {
                return@launch
            }
            val latest = mutableState.value as? WalletLoadedUiState ?: return@launch
            val nextCancelling = (latest.cancellingKeys - trackingKey).toImmutableSet()

            when (result) {
                is Ok -> {
                    val record = result.value
                    val updatedList = mergeLiveRecord(latest.trackedTopUps, trackingKey, record)
                    mutableState.value = latest.copy(
                        trackedTopUps = updatedList,
                        cancellingKeys = nextCancelling,
                        actionFailure = null,
                        highlightedPendingReference = if (latest.highlightedPendingReference == referenceNumber) {
                            null
                        } else {
                            latest.highlightedPendingReference
                        },
                    )
                    refreshPolicyOnly(generation)
                    refreshHistoryFirstPage(generation)
                    ensurePollingIfNeeded()
                }

                is Err -> {
                    val failure = result.failure
                    if (failure is ForbiddenFailure && failure.code == "CUSTOMER_ROLE_REQUIRED") {
                        onScreenStopped()
                        mutableState.value = WalletBuyerOnlyUiState
                        return@launch
                    }
                    if (failure is TopUpNotCancellableFailure) {
                        val terminalStatus = TopUpStatus.fromWire(failure.currentStatus)
                        val updatedList = latest.trackedTopUps.map { item ->
                            if (item.trackingKey == trackingKey || item.referenceNumber == referenceNumber) {
                                item.copy(
                                    state = PendingTransactionState.CONCLUDED,
                                    status = terminalStatus,
                                    liveRecord = item.liveRecord?.copy(
                                        status = terminalStatus,
                                        instructions = null,
                                    ),
                                )
                            } else {
                                item
                            }
                        }.toImmutableList()
                        mutableState.value = latest.copy(
                            trackedTopUps = updatedList,
                            cancellingKeys = nextCancelling,
                            actionFailure = failure,
                        )
                        fetchPendingStatusByReference(
                            generation = generation,
                            referenceNumber = TopUpReference(failure.referenceNumber),
                        )
                        if (terminalStatus == TopUpStatus.SUCCESS) {
                            refreshBalanceOnly(generation)
                        }
                        refreshPolicyOnly(generation)
                        ensurePollingIfNeeded()
                        return@launch
                    }
                    if (failure is NotFoundFailure) {
                        mutableState.value = latest.copy(cancellingKeys = nextCancelling)
                        reloadTrackedTopUps(
                            generation = generation,
                            liveRecordOverride = null,
                            actionFailure = failure,
                            highlightedPendingReference = null,
                        )
                        refreshPolicyOnly(generation)
                        return@launch
                    }
                    mutableState.value = latest.copy(
                        cancellingKeys = nextCancelling,
                        actionFailure = failure,
                    )
                }
            }
        }
    }

    private suspend fun handleTopUpSubmissionResult(
        generation: Long,
        result: com.kinetix.shop.core.result.Result<TopUpRecord>,
    ) {
        if (generation != stateGeneration) {
            return
        }

        when (result) {
            is Ok -> {
                val record = result.value
                reloadTrackedTopUps(
                    generation = generation,
                    liveRecordOverride = record,
                    actionFailure = null,
                    highlightedPendingReference = null,
                )
                if (record.status == TopUpStatus.SUCCESS) {
                    refreshBalanceOnly(generation)
                }
                refreshPolicyOnly(generation)
                ensurePollingIfNeeded()
            }

            is Err -> {
                val failure = result.failure
                if (failure is ForbiddenFailure && failure.code == "CUSTOMER_ROLE_REQUIRED") {
                    onScreenStopped()
                    mutableState.value = WalletBuyerOnlyUiState
                    return
                }

                val explicitPendingRef = (failure as? TopUpLimitExceededFailure)
                    ?.takeIf { it.code == "PENDING_TOP_UP_LIMIT_EXCEEDED" }
                    ?.referenceNumber
                    ?.takeIf { it.isNotBlank() }
                    ?.let { TopUpReference(it) }

                val pendingRefToHighlight = explicitPendingRef ?: resolveLimitRedirectReference(failure)
                reloadTrackedTopUps(
                    generation = generation,
                    liveRecordOverride = null,
                    actionFailure = failure,
                    highlightedPendingReference = pendingRefToHighlight,
                    discoveredPendingReference = explicitPendingRef,
                )

                if (failure is TopUpGatewayPendingFailure) {
                    fetchPendingStatusByReference(
                        generation = generation,
                        referenceNumber = TopUpReference(failure.referenceNumber),
                    )
                    refreshPolicyOnly(generation)
                } else if (explicitPendingRef != null) {
                    fetchPendingStatusByReference(
                        generation = generation,
                        referenceNumber = explicitPendingRef,
                    )
                    refreshPolicyOnly(generation)
                }
                ensurePollingIfNeeded()
            }
        }
    }

    private fun resolveLimitRedirectReference(
        failure: Failure,
    ): TopUpReference? {
        if (failure !is TopUpLimitExceededFailure) {
            return null
        }
        if (failure.code != "WALLET_BALANCE_LIMIT_EXCEEDED" &&
            failure.code != "PENDING_TOP_UP_LIMIT_EXCEEDED"
        ) {
            return null
        }
        val current = mutableState.value as? WalletLoadedUiState ?: return null
        val awaiting = current.trackedTopUps.filter { item ->
            item.isAwaitingSettlement && item.referenceNumber != null
        }
        val withInstructions = awaiting.firstOrNull { item ->
            val instructions = item.liveRecord?.instructions
            instructions != null &&
                (!instructions.virtualAccountNumber.isNullOrBlank() || !instructions.qrCodeUrl.isNullOrBlank())
        }
        return (withInstructions ?: awaiting.firstOrNull())?.referenceNumber
    }

    private fun startLoad(
        showSkeleton: Boolean,
    ) {
        loadJob?.cancel()
        pollingJob?.cancel()
        pollingJob = null
        val generation = ++stateGeneration
        val existingLoaded = mutableState.value as? WalletLoadedUiState
        if (showSkeleton || existingLoaded == null) {
            mutableState.value = WalletLoadingUiState
        } else {
            mutableState.value = existingLoaded.copy(
                isRefreshing = true,
                isTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
            )
        }

        loadJob = viewModelScope.launch {
            val balanceResult = walletRepository.getWalletBalance()
            if (generation != stateGeneration) {
                return@launch
            }

            when (balanceResult) {
                is Err -> {
                    val failure = balanceResult.failure
                    if (failure is ForbiddenFailure && failure.code == "CUSTOMER_ROLE_REQUIRED") {
                        mutableState.value = WalletBuyerOnlyUiState
                    } else if (existingLoaded != null && !showSkeleton) {
                        mutableState.value = existingLoaded.copy(
                            isRefreshing = false,
                            actionFailure = failure,
                        )
                    } else {
                        mutableState.value = WalletErrorUiState(failure = failure)
                    }
                    return@launch
                }

                is Ok -> {
                    val wallet = balanceResult.value
                    val policyResult = walletRepository.getTopUpPolicy()
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    if (policyResult is Err &&
                        policyResult.failure is ForbiddenFailure &&
                        policyResult.failure.code == "CUSTOMER_ROLE_REQUIRED"
                    ) {
                        mutableState.value = WalletBuyerOnlyUiState
                        return@launch
                    }

                    val loadedPolicy = (policyResult as? Ok)?.value ?: existingLoaded?.policy
                    val policyFailure = (policyResult as? Err)?.failure

                    val trackedResult = walletRepository.listTrackedTopUps()
                    if (generation != stateGeneration) {
                        return@launch
                    }

                    val existingLiveByRef = existingLoaded?.trackedTopUps
                        ?.mapNotNull { item -> item.liveRecord?.let { item.referenceNumber to it } }
                        ?.toMap()
                        ?: emptyMap()

                    val (baseItems, ledgerFailure) = when (trackedResult) {
                        is Ok -> trackedResult.value.map { item ->
                            val cachedLive = item.referenceNumber?.let { existingLiveByRef[it] }
                            if (cachedLive != null) {
                                item.copy(
                                    liveRecord = cachedLive,
                                    status = cachedLive.status,
                                )
                            } else {
                                item
                            }
                        } to null

                        is Err -> emptyList<TrackedTopUpItem>() to trackedResult.failure
                    }

                    val mergedItems = ensureDiscoveredPendingItem(
                        items = baseItems,
                        discoveredReference = loadedPolicy?.activePendingReferenceNumber,
                        existingLiveByRef = existingLiveByRef,
                    )

                    val historyResult = walletRepository.listTopUpHistory(
                        page = 1,
                        pageSize = HISTORY_PAGE_SIZE,
                    )
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    if (historyResult is Err &&
                        historyResult.failure is ForbiddenFailure &&
                        historyResult.failure.code == "CUSTOMER_ROLE_REQUIRED"
                    ) {
                        mutableState.value = WalletBuyerOnlyUiState
                        return@launch
                    }
                    val loadedHistory = (historyResult as? Ok)?.value
                    val historyItems = loadedHistory?.items ?: existingLoaded?.topUpHistory ?: persistentListOf()
                    val historyPage = loadedHistory?.page ?: existingLoaded?.historyPage ?: 1
                    val hasMoreHistory = loadedHistory?.hasNextPage ?: existingLoaded?.hasMoreHistory ?: false
                    val historyFailure = (historyResult as? Err)?.failure

                    mutableState.value = WalletLoadedUiState(
                        wallet = wallet,
                        policy = loadedPolicy,
                        policyUnavailableFailure = policyFailure,
                        trackedTopUps = mergedItems,
                        topUpHistory = historyItems,
                        historyPage = historyPage,
                        hasMoreHistory = hasMoreHistory,
                        historyUnavailableFailure = historyFailure,
                        isTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                        isRefreshing = false,
                        ledgerUnavailableFailure = ledgerFailure,
                        amountInput = draftAmountInput,
                        selectedMethod = draftSelectedMethod,
                        selectedBank = draftSelectedBank,
                    )

                    hydratePendingTopUpStatuses(generation)
                    ensurePollingIfNeeded()
                }
            }
        }
    }

    private suspend fun reloadTrackedTopUps(
        generation: Long,
        liveRecordOverride: TopUpRecord?,
        actionFailure: Failure?,
        highlightedPendingReference: TopUpReference?,
        discoveredPendingReference: TopUpReference? = null,
    ) {
        if (generation != stateGeneration) {
            return
        }
        val current = mutableState.value as? WalletLoadedUiState ?: return
        val existingLiveByRef = current.trackedTopUps
            .mapNotNull { item -> item.liveRecord?.let { item.referenceNumber to it } }
            .toMap()

        when (val trackedResult = walletRepository.listTrackedTopUps()) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val mergedBase = trackedResult.value.map { item ->
                    val overrideMatch = if (liveRecordOverride != null && item.referenceNumber == liveRecordOverride.referenceNumber) {
                        liveRecordOverride
                    } else {
                        item.referenceNumber?.let { existingLiveByRef[it] }
                    }
                    if (overrideMatch != null) {
                        item.copy(
                            liveRecord = overrideMatch,
                            status = overrideMatch.status,
                        )
                    } else {
                        item
                    }
                }
                val mergedWithServerPending = ensureDiscoveredPendingItem(
                    items = mergedBase,
                    discoveredReference = discoveredPendingReference ?: current.policy?.activePendingReferenceNumber,
                    existingLiveByRef = existingLiveByRef,
                )
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                mutableState.value = latest.copy(
                    trackedTopUps = mergedWithServerPending,
                    isTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                    isSubmitting = false,
                    activeSubmissionKey = null,
                    checkingStatusKeys = persistentSetOf(),
                    cancellingKeys = persistentSetOf(),
                    ledgerUnavailableFailure = null,
                    actionFailure = actionFailure,
                    highlightedPendingReference = highlightedPendingReference,
                )
            }

            is Err -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                val fallbackWithDiscovered = ensureDiscoveredPendingItem(
                    items = latest.trackedTopUps,
                    discoveredReference = discoveredPendingReference,
                    existingLiveByRef = existingLiveByRef,
                )
                mutableState.value = latest.copy(
                    trackedTopUps = fallbackWithDiscovered,
                    isSubmitting = false,
                    activeSubmissionKey = null,
                    checkingStatusKeys = persistentSetOf(),
                    cancellingKeys = persistentSetOf(),
                    ledgerUnavailableFailure = trackedResult.failure,
                    actionFailure = actionFailure,
                    highlightedPendingReference = highlightedPendingReference,
                )
            }
        }
    }

    private fun ensureDiscoveredPendingItem(
        items: List<TrackedTopUpItem>,
        discoveredReference: TopUpReference?,
        existingLiveByRef: Map<TopUpReference?, TopUpRecord>,
    ): ImmutableList<TrackedTopUpItem> {
        if (discoveredReference == null) {
            return items.toImmutableList()
        }
        val alreadyTracked = items.any { it.referenceNumber == discoveredReference }
        if (alreadyTracked) {
            return items.toImmutableList()
        }
        val cachedLive = existingLiveByRef[discoveredReference]
        val discoveredItem = TrackedTopUpItem(
            idempotencyKey = null,
            state = if (cachedLive == null || cachedLive.status.shouldPoll) {
                PendingTransactionState.AWAITING_SETTLEMENT
            } else {
                PendingTransactionState.CONCLUDED
            },
            requestedAmountRupiah = null,
            requestedPaymentMethod = cachedLive?.paymentMethod ?: TopUpPaymentMethod.UNKNOWN,
            requestedBank = VirtualAccountBank.fromWire(cachedLive?.instructions?.bank),
            referenceNumber = discoveredReference,
            status = cachedLive?.status ?: TopUpStatus.PENDING,
            liveRecord = cachedLive,
            createdAtEpochSeconds = 0L,
            updatedAtEpochSeconds = 0L,
        )
        return (listOf(discoveredItem) + items).toImmutableList()
    }

    private suspend fun hydratePendingTopUpStatuses(
        generation: Long,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        val awaiting = current.trackedTopUps.filter { item ->
            item.isAwaitingSettlement && item.referenceNumber != null
        }
        if (awaiting.isEmpty()) {
            return
        }

        var balanceNeedsRefresh = false
        var policyNeedsRefresh = false
        for (item in awaiting) {
            if (generation != stateGeneration) {
                return
            }
            val ref = item.referenceNumber ?: continue
            when (val statusResult = walletRepository.refreshTopUpStatus(ref, item.idempotencyKey)) {
                is Ok -> {
                    val record = statusResult.value
                    val latest = mutableState.value as? WalletLoadedUiState ?: return
                    mutableState.value = latest.copy(
                        trackedTopUps = mergeLiveRecord(latest.trackedTopUps, item.trackingKey, record),
                    )
                    if (record.status == TopUpStatus.SUCCESS) {
                        balanceNeedsRefresh = true
                    }
                    if (!record.status.shouldPoll) {
                        policyNeedsRefresh = true
                    }
                }

                is Err -> {
                    val failure = statusResult.failure
                    if (failure is ForbiddenFailure && failure.code == "CUSTOMER_ROLE_REQUIRED") {
                        onScreenStopped()
                        mutableState.value = WalletBuyerOnlyUiState
                        return
                    }
                    if (failure is RateLimitedFailure) {
                        break
                    }
                }
            }
        }

        if (balanceNeedsRefresh && generation == stateGeneration) {
            refreshBalanceOnly(generation)
        }
        if (policyNeedsRefresh && generation == stateGeneration) {
            refreshPolicyOnly(generation)
        }
    }

    private suspend fun fetchPendingStatusByReference(
        generation: Long,
        referenceNumber: TopUpReference,
    ) {
        val current = mutableState.value as? WalletLoadedUiState ?: return
        val matching = current.trackedTopUps.firstOrNull { it.referenceNumber == referenceNumber }
        when (val result = walletRepository.refreshTopUpStatus(referenceNumber, matching?.idempotencyKey)) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                val trackingKey = matching?.trackingKey ?: referenceNumber.value
                val updated = mergeLiveRecord(latest.trackedTopUps, trackingKey, result.value)
                mutableState.value = latest.copy(trackedTopUps = updated)
                if (result.value.status == TopUpStatus.SUCCESS) {
                    refreshBalanceOnly(generation)
                }
            }

            is Err -> Unit
        }
    }

    private suspend fun refreshBalanceOnly(
        generation: Long,
    ) {
        if (generation != stateGeneration) {
            return
        }
        when (val balanceResult = walletRepository.getWalletBalance()) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                mutableState.value = latest.copy(wallet = balanceResult.value)
            }

            is Err -> Unit
        }
    }

    private suspend fun refreshPolicyOnly(
        generation: Long,
    ) {
        if (generation != stateGeneration) {
            return
        }
        when (val policyResult = walletRepository.getTopUpPolicy()) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                mutableState.value = latest.copy(
                    policy = policyResult.value,
                    policyUnavailableFailure = null,
                )
            }

            is Err -> Unit
        }
    }

    private fun ensurePollingIfNeeded() {
        if (!isScreenStarted) {
            pollingJob?.cancel()
            pollingJob = null
            return
        }
        val current = mutableState.value as? WalletLoadedUiState ?: return
        val hasPollable = current.trackedTopUps.any { item ->
            item.isAwaitingSettlement && item.referenceNumber != null
        }
        if (!hasPollable) {
            pollingJob?.cancel()
            pollingJob = null
            return
        }
        if (pollingJob?.isActive == true) {
            return
        }

        val generation = stateGeneration
        pollingJob = viewModelScope.launch {
            var nextDelayMillis = NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS
            while (isActive && isScreenStarted && generation == stateGeneration) {
                delay(nextDelayMillis)
                if (!isScreenStarted || generation != stateGeneration) {
                    break
                }
                val loaded = mutableState.value as? WalletLoadedUiState ?: break
                val pendingItems = loaded.trackedTopUps.filter { item ->
                    item.isAwaitingSettlement && item.referenceNumber != null
                }
                if (pendingItems.isEmpty()) {
                    break
                }

                nextDelayMillis = NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS
                var balanceNeedsRefresh = false
                var policyNeedsRefresh = false
                var stoppedByAuthOrRole = false

                for (item in pendingItems) {
                    if (!isScreenStarted || generation != stateGeneration) {
                        break
                    }
                    val ref = item.referenceNumber ?: continue
                    when (val result = walletRepository.refreshTopUpStatus(ref, item.idempotencyKey)) {
                        is Ok -> {
                            val record = result.value
                            val latest = mutableState.value as? WalletLoadedUiState ?: break
                            mutableState.value = latest.copy(
                                trackedTopUps = mergeLiveRecord(latest.trackedTopUps, item.trackingKey, record),
                            )
                            if (record.status == TopUpStatus.SUCCESS) {
                                balanceNeedsRefresh = true
                            }
                            if (!record.status.shouldPoll) {
                                policyNeedsRefresh = true
                            }
                        }

                        is Err -> {
                            when (val failure = result.failure) {
                                is ForbiddenFailure -> {
                                    if (failure.code == "CUSTOMER_ROLE_REQUIRED") {
                                        stoppedByAuthOrRole = true
                                        mutableState.value = WalletBuyerOnlyUiState
                                        break
                                    }
                                }

                                is RateLimitedFailure -> {
                                    val waitSeconds = (failure.retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS)
                                        .coerceAtLeast(1)
                                    nextDelayMillis = maxOf(
                                        NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS,
                                        waitSeconds * NetworkPolicy.ONE_SECOND_MILLIS,
                                    )
                                    break
                                }

                                is NotFoundFailure -> {
                                    reloadTrackedTopUps(
                                        generation = generation,
                                        liveRecordOverride = null,
                                        actionFailure = null,
                                        highlightedPendingReference = null,
                                    )
                                    policyNeedsRefresh = true
                                }

                                else -> Unit
                            }
                        }
                    }
                }

                if (stoppedByAuthOrRole) {
                    break
                }
                if (balanceNeedsRefresh && generation == stateGeneration) {
                    refreshBalanceOnly(generation)
                }
                if (policyNeedsRefresh && generation == stateGeneration) {
                    refreshPolicyOnly(generation)
                }

                val afterPoll = mutableState.value as? WalletLoadedUiState ?: break
                val stillPollable = afterPoll.trackedTopUps.any { item ->
                    item.isAwaitingSettlement && item.referenceNumber != null
                }
                if (!stillPollable) {
                    break
                }
            }
            pollingJob = null
        }
    }

    private fun mergeLiveRecord(
        items: List<TrackedTopUpItem>,
        trackingKey: String,
        record: TopUpRecord,
    ): ImmutableList<TrackedTopUpItem> {
        return items.map { item ->
            if (item.trackingKey == trackingKey || item.referenceNumber == record.referenceNumber) {
                item.copy(
                    state = if (record.status.shouldPoll) {
                        PendingTransactionState.AWAITING_SETTLEMENT
                    } else {
                        PendingTransactionState.CONCLUDED
                    },
                    referenceNumber = record.referenceNumber,
                    status = record.status,
                    liveRecord = record,
                )
            } else {
                item
            }
        }.toImmutableList()
    }

    private suspend fun refreshHistoryFirstPage(
        generation: Long,
    ) {
        if (generation != stateGeneration) {
            return
        }
        when (val result = walletRepository.listTopUpHistory(page = 1, pageSize = HISTORY_PAGE_SIZE)) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? WalletLoadedUiState ?: return
                val page = result.value
                val merged = if (latest.historyPage > 1) {
                    mergeHistoryItems(page.items, latest.topUpHistory)
                } else {
                    page.items
                }
                mutableState.value = latest.copy(
                    topUpHistory = merged,
                    hasMoreHistory = if (latest.historyPage > 1) latest.hasMoreHistory else page.hasNextPage,
                    historyUnavailableFailure = null,
                )
            }

            is Err -> Unit
        }
    }

    private fun mergeHistoryItems(
        primary: List<TopUpHistoryItem>,
        secondary: List<TopUpHistoryItem>,
    ): ImmutableList<TopUpHistoryItem> {
        val seen = linkedMapOf<String, TopUpHistoryItem>()
        primary.forEach { seen[it.referenceNumber.value] = it }
        secondary.forEach { item ->
            if (!seen.containsKey(item.referenceNumber.value)) {
                seen[item.referenceNumber.value] = item
            }
        }
        return seen.values.toImmutableList()
    }

    private fun parseWholeRupiah(
        raw: String,
    ): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        val stripped = trimmed
            .replace("Rp", "", ignoreCase = true)
            .replace("IDR", "", ignoreCase = true)
            .replace(".", "")
            .replace(",", "")
            .replace(" ", "")
        if (stripped.isEmpty() || !stripped.all { it.isDigit() }) {
            return null
        }
        return stripped.toLongOrNull()
    }

    private fun normalizeDraftAmount(
        raw: String,
    ): String {
        return raw.filter { it.isDigit() }.take(MAX_AMOUNT_DIGITS)
    }

    private fun resolveInitialAmountInput(
        handle: SavedStateHandle,
    ): String {
        val savedDraft = handle.get<String>(KEY_DRAFT_AMOUNT)
        if (savedDraft != null) {
            return normalizeDraftAmount(savedDraft)
        }
        val routePrefill = handle.get<Long>(KEY_ROUTE_PREFILL_AMOUNT)
        if (routePrefill != null && routePrefill > 0L) {
            return normalizeDraftAmount(routePrefill.toString())
        }
        return ""
    }

    private fun resolveInitialMethod(
        handle: SavedStateHandle,
    ): TopUpPaymentMethod {
        val wire = handle.get<String>(KEY_DRAFT_METHOD) ?: return TopUpPaymentMethod.MIDTRANS_VA
        val parsed = TopUpPaymentMethod.fromWire(wire)
        return if (parsed == TopUpPaymentMethod.UNKNOWN) {
            TopUpPaymentMethod.MIDTRANS_VA
        } else {
            parsed
        }
    }

    private fun resolveInitialBank(
        handle: SavedStateHandle,
    ): VirtualAccountBank {
        val wire = handle.get<String>(KEY_DRAFT_BANK) ?: return VirtualAccountBank.BCA
        return VirtualAccountBank.fromWire(wire) ?: VirtualAccountBank.BCA
    }

    companion object {
        private const val HISTORY_PAGE_SIZE = 20
        private const val MAX_AMOUNT_DIGITS = 9
        private const val KEY_DRAFT_AMOUNT = "wallet_draft_amount"
        private const val KEY_DRAFT_METHOD = "wallet_draft_method"
        private const val KEY_DRAFT_BANK = "wallet_draft_bank"
        private const val KEY_ROUTE_PREFILL_AMOUNT = "prefillAmountRupiah"
    }
}
