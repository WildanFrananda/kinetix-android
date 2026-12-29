package com.kinetix.shop.viewmodels.checkout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.config.TurnstileConfig
import com.kinetix.shop.core.failure.CheckoutTierRefusedFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.BotChallengeHelper
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.profile.DeliveryProfile
import com.kinetix.shop.repositories.cart.CartRepository
import com.kinetix.shop.repositories.checkout.CheckoutRepository
import com.kinetix.shop.repositories.profile.ProfileRepository
import com.kinetix.shop.repositories.wallet.WalletRepository
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.state.checkout.CheckoutCompletedUiState
import com.kinetix.shop.state.checkout.CheckoutErrorUiState
import com.kinetix.shop.state.checkout.CheckoutLoadingUiState
import com.kinetix.shop.state.checkout.CheckoutReadyUiState
import com.kinetix.shop.state.checkout.CheckoutUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class CheckoutViewModel @Inject constructor(
    private val cartRepository: CartRepository,
    private val profileRepository: ProfileRepository,
    private val walletRepository: WalletRepository,
    private val checkoutRepository: CheckoutRepository,
    private val featureFlagProvider: FeatureFlagProvider,
    private val turnstileConfig: TurnstileConfig,
) : ViewModel() {
    constructor(
        cartRepository: CartRepository,
        profileRepository: ProfileRepository,
        walletRepository: WalletRepository,
        checkoutRepository: CheckoutRepository,
        featureFlagProvider: FeatureFlagProvider,
    ) : this(
        cartRepository = cartRepository,
        profileRepository = profileRepository,
        walletRepository = walletRepository,
        checkoutRepository = checkoutRepository,
        featureFlagProvider = featureFlagProvider,
        turnstileConfig = TurnstileConfig(),
    )

    private val mutableState = MutableStateFlow<CheckoutUiState>(CheckoutLoadingUiState)
    val uiState: StateFlow<CheckoutUiState> = mutableState.asStateFlow()

    private var loadJob: Job? = null
    private var submitJob: Job? = null
    private var quoteJob: Job? = null
    private var waitingRoomJob: Job? = null
    private var isScreenStarted: Boolean = false
    private var hasStoppedSinceStart: Boolean = false
    private var stateGeneration: Long = 0L
    private var pendingBotInput: CheckoutInput? = null
    private var pendingBotRetryKey: IdempotencyKey? = null

    init {
        startLoad(showSkeleton = true)
    }

    fun onScreenStarted() {
        val returningFromBackground = hasStoppedSinceStart
        hasStoppedSinceStart = false
        isScreenStarted = true
        val current = mutableState.value as? CheckoutReadyUiState
        if (current != null) {
            mutableState.value = current.copy(
                isCheckoutEnabled = featureFlagProvider.isCheckoutEnabled(),
                isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
            )
            if (returningFromBackground && !current.isSubmitting) {
                refreshWalletAndFlags()
            }
            ensureWaitingRoomPollingIfNeeded()
        }
    }

    fun onScreenStopped() {
        isScreenStarted = false
        hasStoppedSinceStart = true
        waitingRoomJob?.cancel()
        waitingRoomJob = null
    }

    fun refresh() {
        val showSkeleton = mutableState.value !is CheckoutReadyUiState
        startLoad(showSkeleton = showSkeleton)
    }

    fun clearActionFailure() {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        if (current.actionFailure != null) {
            mutableState.value = current.copy(actionFailure = null)
        }
    }

    fun onRecipientNameChanged(
        value: String,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            recipientNameInput = value,
            hasEditedForm = true,
            actionFailure = null,
        )
    }

    fun onRecipientPhoneChanged(
        value: String,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            recipientPhoneInput = value,
            hasEditedForm = true,
            actionFailure = null,
        )
    }

    fun onShippingAddressChanged(
        value: String,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            shippingAddressInput = value,
            hasEditedForm = true,
            actionFailure = null,
        )
        scheduleQuote(immediate = false)
    }

    fun onShippingTierSelected(
        tier: ShippingServiceTier?,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            selectedTier = tier,
            hasEditedForm = true,
            actionFailure = null,
        )
        scheduleQuote(immediate = true)
    }

    fun onVoucherCodeChanged(
        value: String,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            voucherCodeInput = value,
            voucherExcluded = false,
            hasEditedForm = true,
            actionFailure = null,
        )
        scheduleQuote(immediate = false)
    }

    fun onVoucherExcludedChanged(
        excluded: Boolean,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            voucherExcluded = excluded,
            voucherCodeInput = if (excluded) "" else current.voucherCodeInput,
            hasEditedForm = true,
            actionFailure = null,
        )
        scheduleQuote(immediate = true)
    }

    fun refreshQuote() {
        scheduleQuote(immediate = true)
    }

    fun placeOrder() {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        val resolvedVoucher = when {
            current.voucherExcluded -> ""
            current.voucherCodeInput.trim().isNotEmpty() -> current.voucherCodeInput.trim()
            else -> null
        }
        placeOrder(
            shippingAddress = current.shippingAddressInput,
            recipientName = current.recipientNameInput,
            recipientPhone = current.recipientPhoneInput,
            shippingServiceTier = current.selectedTier,
            voucherCode = resolvedVoucher,
        )
    }

    fun placeOrder(
        shippingAddress: String,
        recipientName: String,
        recipientPhone: String,
        shippingServiceTier: ShippingServiceTier?,
        voucherCode: String?,
    ) {
        val input = CheckoutInput(
            shippingAddress = shippingAddress,
            recipientName = recipientName,
            recipientPhone = recipientPhone,
            shippingServiceTier = shippingServiceTier,
            voucherCode = voucherCode,
        )
        submitNewCheckout(
            input = input,
            turnstileToken = null,
        )
    }

    fun retryUnfinishedCheckout() {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        val attempt = current.unfinishedAttempt ?: return
        submitRetryCheckout(
            idempotencyKey = attempt.idempotencyKey,
            turnstileToken = null,
        )
    }

    fun discardUnfinishedCheckout() {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        val attempt = current.unfinishedAttempt ?: return
        if (submitJob?.isActive == true) {
            return
        }

        val generation = ++stateGeneration
        mutableState.value = current.copy(
            isSubmitting = true,
            actionFailure = null,
        )

        submitJob = viewModelScope.launch {
            when (val result = checkoutRepository.discardUnfinishedCheckout(attempt.idempotencyKey)) {
                is Ok -> {
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    val latest = mutableState.value as? CheckoutReadyUiState ?: return@launch
                    mutableState.value = latest.copy(
                        unfinishedAttempt = null,
                        isSubmitting = false,
                        actionFailure = null,
                    )
                    refreshCartInBackground(generation)
                }

                is Err -> {
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    val latest = mutableState.value as? CheckoutReadyUiState ?: return@launch
                    mutableState.value = latest.copy(
                        isSubmitting = false,
                        actionFailure = result.failure,
                    )
                }
            }
        }
    }

    fun submitBotChallengeToken(
        token: String,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(botChallengeUrl = null)
        val retryKey = pendingBotRetryKey
        val input = pendingBotInput
        pendingBotRetryKey = null
        pendingBotInput = null

        if (retryKey != null) {
            submitRetryCheckout(
                idempotencyKey = retryKey,
                turnstileToken = token,
            )
        } else if (input != null) {
            submitNewCheckout(
                input = input,
                turnstileToken = token,
            )
        }
    }

    fun cancelBotChallenge() {
        pendingBotInput = null
        pendingBotRetryKey = null
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        if (current.botChallengeUrl != null) {
            mutableState.value = current.copy(botChallengeUrl = null)
        }
    }

    fun failBotChallenge() {
        pendingBotInput = null
        pendingBotRetryKey = null
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            botChallengeUrl = null,
            actionFailure = ForbiddenFailure(code = "BOT_CHALLENGE_FAILED"),
        )
    }

    fun checkWaitingRoomNow() {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        if (current.waitingRoomStatus == null) {
            return
        }
        val generation = stateGeneration
        viewModelScope.launch {
            pollWaitingRoomOnce(generation)
        }
    }

    fun dismissWaitingRoom() {
        waitingRoomJob?.cancel()
        waitingRoomJob = null
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        mutableState.value = current.copy(
            waitingRoomStatus = null,
            waitingRoomCountdownSeconds = null,
        )
    }

    private fun submitNewCheckout(
        input: CheckoutInput,
        turnstileToken: String?,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        val checkoutEnabled = featureFlagProvider.isCheckoutEnabled()
        if (!checkoutEnabled) {
            mutableState.value = current.copy(isCheckoutEnabled = false)
            return
        }
        if (submitJob?.isActive == true) {
            return
        }
        if (current.unfinishedAttempt != null) {
            mutableState.value = current.copy(
                actionFailure = ConflictFailure(code = "CHECKOUT_ATTEMPT_PENDING"),
            )
            return
        }
        if (current.cart.items.isEmpty()) {
            mutableState.value = current.copy(
                actionFailure = ValidationFailure(code = "CART_EMPTY"),
            )
            return
        }
        if (current.cart.hasMultipleMerchants()) {
            mutableState.value = current.copy(
                actionFailure = ValidationFailure(code = "CART_SPANS_TWO_MERCHANTS"),
            )
            return
        }

        val generation = ++stateGeneration
        waitingRoomJob?.cancel()
        waitingRoomJob = null
        mutableState.value = current.copy(
            isSubmitting = true,
            actionFailure = null,
            botChallengeUrl = null,
            waitingRoomStatus = null,
            waitingRoomCountdownSeconds = null,
        )

        submitJob = viewModelScope.launch {
            val result = checkoutRepository.placeOrder(
                input = input,
                turnstileToken = turnstileToken,
            )
            handleCheckoutResult(
                generation = generation,
                result = result,
                botRetryInput = input,
                botRetryKey = null,
                hadTurnstileToken = turnstileToken != null,
            )
        }
    }

    private fun submitRetryCheckout(
        idempotencyKey: IdempotencyKey,
        turnstileToken: String?,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        if (submitJob?.isActive == true) {
            return
        }

        val generation = ++stateGeneration
        waitingRoomJob?.cancel()
        waitingRoomJob = null
        mutableState.value = current.copy(
            isSubmitting = true,
            actionFailure = null,
            botChallengeUrl = null,
            waitingRoomStatus = null,
            waitingRoomCountdownSeconds = null,
        )

        submitJob = viewModelScope.launch {
            val result = checkoutRepository.retryUnfinishedCheckout(
                idempotencyKey = idempotencyKey,
                turnstileToken = turnstileToken,
            )
            handleCheckoutResult(
                generation = generation,
                result = result,
                botRetryInput = null,
                botRetryKey = idempotencyKey,
                hadTurnstileToken = turnstileToken != null,
            )
        }
    }

    private suspend fun handleCheckoutResult(
        generation: Long,
        result: Result<PlacedOrder>,
        botRetryInput: CheckoutInput?,
        botRetryKey: IdempotencyKey?,
        hadTurnstileToken: Boolean,
    ) {
        if (generation != stateGeneration) {
            return
        }

        when (result) {
            is Ok -> {
                waitingRoomJob?.cancel()
                waitingRoomJob = null
                val order = result.value
                val cartAfterOrder = cartRepository.getCart()
                if (generation != stateGeneration) {
                    return
                }
                when (cartAfterOrder) {
                    is Ok -> {
                        mutableState.value = CheckoutCompletedUiState(
                            order = order,
                            remainingCart = cartAfterOrder.value,
                            cartRefreshFailed = false,
                        )
                    }

                    is Err -> {
                        mutableState.value = CheckoutCompletedUiState(
                            order = order,
                            remainingCart = null,
                            cartRefreshFailed = true,
                        )
                    }
                }
            }

            is Err -> {
                val failure = result.failure
                val latest = mutableState.value as? CheckoutReadyUiState ?: return
                val refreshedUnfinished = checkoutRepository.getUnfinishedCheckout()
                if (generation != stateGeneration) {
                    return
                }

                val nextUnfinished = when (refreshedUnfinished) {
                    is Ok -> refreshedUnfinished.value
                    is Err -> latest.unfinishedAttempt
                }
                val nextLedgerFailure = (refreshedUnfinished as? Err)?.failure

                if (BotChallengeHelper.isBotChallengeFailure(failure) && !hadTurnstileToken) {
                    val challengeUrl = BotChallengeHelper.resolveChallengeUrl(
                        baseUrl = turnstileConfig.baseUrl,
                        challengePath = (failure as? ForbiddenFailure)?.challengeUrl,
                    )
                    if (challengeUrl != null) {
                        pendingBotInput = botRetryInput
                        pendingBotRetryKey = botRetryKey
                        mutableState.value = latest.copy(
                            unfinishedAttempt = nextUnfinished,
                            ledgerUnavailableFailure = nextLedgerFailure,
                            isSubmitting = false,
                            actionFailure = null,
                            botChallengeUrl = challengeUrl,
                        )
                        return
                    }
                }

                if (failure is CheckoutWaitingRoomFailure) {
                    val status = WaitingRoomStatus(
                        active = true,
                        admitted = false,
                        position = failure.position,
                        ahead = failure.ahead,
                        totalQueued = failure.totalQueued,
                        pollAfterSeconds = failure.pollAfterSeconds,
                        expiresInSeconds = null,
                    )
                    mutableState.value = latest.copy(
                        unfinishedAttempt = nextUnfinished,
                        ledgerUnavailableFailure = nextLedgerFailure,
                        isSubmitting = false,
                        actionFailure = null,
                        waitingRoomStatus = status,
                        waitingRoomCountdownSeconds = status.pollAfterSeconds,
                    )
                    ensureWaitingRoomPollingIfNeeded()
                    return
                }

                val nextTiers = if (failure is CheckoutTierRefusedFailure) {
                    failure.availableTiers.mapNotNull { ShippingServiceTier.fromWire(it) }.toImmutableList()
                } else {
                    latest.availableTiersOverride
                }

                mutableState.value = latest.copy(
                    unfinishedAttempt = nextUnfinished,
                    ledgerUnavailableFailure = nextLedgerFailure,
                    isSubmitting = false,
                    isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                    actionFailure = failure,
                    availableTiersOverride = nextTiers,
                )

                if (shouldRefreshCartAfterFailure(failure)) {
                    refreshCartInBackground(generation)
                }
            }
        }
    }

    private fun shouldRefreshCartAfterFailure(
        failure: Failure,
    ): Boolean {
        val code = (failure as? ValidationFailure)?.code
        return code == "CART_EMPTY" ||
            code == "CART_SPANS_TWO_MERCHANTS" ||
            code == "CART_LINE_QUANTITY_OUT_OF_RANGE"
    }

    private fun startLoad(
        showSkeleton: Boolean,
    ) {
        loadJob?.cancel()
        quoteJob?.cancel()
        waitingRoomJob?.cancel()
        waitingRoomJob = null
        val generation = ++stateGeneration
        val existingReady = mutableState.value as? CheckoutReadyUiState
        if (showSkeleton || existingReady == null) {
            mutableState.value = CheckoutLoadingUiState
        } else {
            mutableState.value = existingReady.copy(
                isRefreshing = true,
                isCheckoutEnabled = featureFlagProvider.isCheckoutEnabled(),
                isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
            )
        }

        loadJob = viewModelScope.launch {
            val cartResult = cartRepository.getCart()
            if (generation != stateGeneration) {
                return@launch
            }

            when (cartResult) {
                is Err -> {
                    if (existingReady != null && !showSkeleton) {
                        mutableState.value = existingReady.copy(
                            isRefreshing = false,
                            actionFailure = cartResult.failure,
                        )
                    } else {
                        mutableState.value = CheckoutErrorUiState(failure = cartResult.failure)
                    }
                    return@launch
                }

                is Ok -> {
                    val cart = cartResult.value
                    val unfinishedResult = checkoutRepository.getUnfinishedCheckout()
                    if (generation != stateGeneration) {
                        return@launch
                    }

                    val profileResult = profileRepository.getProfile()
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    val confirmedProfile = when (profileResult) {
                        is Ok -> profileResult.value.takeIf { it.isConfirmed }
                        is Err -> profileRepository.getCachedProfile()?.takeIf { it.isConfirmed }
                    } ?: existingReady?.confirmedProfile

                    val walletResult = walletRepository.getWalletBalance()
                    if (generation != stateGeneration) {
                        return@launch
                    }
                    val wallet = (walletResult as? Ok)?.value ?: existingReady?.wallet
                    val walletUnavailable = walletResult is Err
                    val unfinished = (unfinishedResult as? Ok)?.value
                    val keepDraft = existingReady?.hasEditedForm == true
                    val formattedProfileAddress = confirmedProfile?.let { formatProfileAddress(it) }.orEmpty()

                    val nextName = if (keepDraft) {
                        existingReady.recipientNameInput
                    } else {
                        unfinished?.recipientName
                            ?: confirmedProfile?.fullName
                            ?: existingReady?.recipientNameInput.orEmpty()
                    }
                    val nextPhone = if (keepDraft) {
                        existingReady.recipientPhoneInput
                    } else {
                        unfinished?.recipientPhone
                            ?: confirmedProfile?.phoneNumber
                            ?: existingReady?.recipientPhoneInput.orEmpty()
                    }
                    val nextAddress = if (keepDraft) {
                        existingReady.shippingAddressInput
                    } else {
                        unfinished?.shippingAddress
                            ?: formattedProfileAddress.ifEmpty { existingReady?.shippingAddressInput.orEmpty() }
                    }
                    val nextTier = if (keepDraft) {
                        existingReady.selectedTier
                    } else {
                        unfinished?.shippingServiceTier ?: existingReady?.selectedTier
                    }
                    val nextVoucher = if (keepDraft) {
                        existingReady.voucherCodeInput
                    } else {
                        unfinished?.voucherCode?.takeIf { it.isNotBlank() }
                            ?: existingReady?.voucherCodeInput.orEmpty()
                    }
                    val nextVoucherExcluded = keepDraft && existingReady.voucherExcluded

                    mutableState.value = CheckoutReadyUiState(
                        cart = cart,
                        wallet = wallet,
                        walletUnavailable = walletUnavailable,
                        confirmedProfile = confirmedProfile,
                        unfinishedAttempt = unfinished,
                        isCheckoutEnabled = featureFlagProvider.isCheckoutEnabled(),
                        isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                        recipientNameInput = nextName,
                        recipientPhoneInput = nextPhone,
                        shippingAddressInput = nextAddress,
                        selectedTier = nextTier,
                        voucherCodeInput = nextVoucher,
                        voucherExcluded = nextVoucherExcluded,
                        hasEditedForm = keepDraft,
                        quote = existingReady?.quote,
                        isRefreshing = false,
                        ledgerUnavailableFailure = (unfinishedResult as? Err)?.failure,
                    )

                    if (nextAddress.isNotBlank() &&
                        cart.items.isNotEmpty() &&
                        !cart.hasMultipleMerchants() &&
                        unfinished == null
                    ) {
                        scheduleQuote(immediate = true)
                    }
                }
            }
        }
    }

    private fun scheduleQuote(
        immediate: Boolean,
    ) {
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        quoteJob?.cancel()
        if (current.cart.items.isEmpty() ||
            current.cart.hasMultipleMerchants() ||
            current.unfinishedAttempt != null ||
            current.shippingAddressInput.trim().isEmpty()
        ) {
            mutableState.value = current.copy(
                quote = null,
                isQuoting = false,
                quoteFailure = null,
            )
            return
        }

        val generation = stateGeneration
        val addressSnapshot = current.shippingAddressInput.trim()
        val tierSnapshot = current.selectedTier
        val voucherSnapshot = when {
            current.voucherExcluded -> ""
            current.voucherCodeInput.trim().isNotEmpty() -> current.voucherCodeInput.trim()
            else -> null
        }

        quoteJob = viewModelScope.launch {
            if (!immediate) {
                delay(QUOTE_DEBOUNCE_MILLIS.milliseconds)
            }
            if (generation != stateGeneration) {
                return@launch
            }
            val beforeCall = mutableState.value as? CheckoutReadyUiState ?: return@launch
            mutableState.value = beforeCall.copy(
                isQuoting = true,
                quoteFailure = null,
            )
            val result = checkoutRepository.quoteCheckout(
                shippingAddress = addressSnapshot,
                shippingServiceTier = tierSnapshot,
                voucherCode = voucherSnapshot,
            )
            if (generation != stateGeneration) {
                return@launch
            }
            val latest = mutableState.value as? CheckoutReadyUiState ?: return@launch
            when (result) {
                is Ok -> {
                    val fetchedQuote = result.value
                    val resolvedTier = latest.selectedTier ?: fetchedQuote.selectedServiceTier
                    mutableState.value = latest.copy(
                        quote = fetchedQuote,
                        selectedTier = resolvedTier,
                        isQuoting = false,
                        quoteFailure = null,
                        availableTiersOverride = persistentListOf(),
                    )
                }

                is Err -> {
                    val failure = result.failure
                    val nextTiers = if (failure is CheckoutTierRefusedFailure) {
                        failure.availableTiers.mapNotNull { ShippingServiceTier.fromWire(it) }.toImmutableList()
                    } else {
                        latest.availableTiersOverride
                    }
                    mutableState.value = latest.copy(
                        quote = null,
                        isQuoting = false,
                        quoteFailure = failure,
                        availableTiersOverride = nextTiers,
                    )
                }
            }
        }
    }

    private fun formatProfileAddress(
        profile: DeliveryProfile,
    ): String {
        return listOf(
            profile.streetAddress,
            profile.city,
            profile.postalCode,
        ).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
    }

    private fun refreshWalletAndFlags() {
        val generation = stateGeneration
        viewModelScope.launch {
            val walletResult = walletRepository.getWalletBalance()
            if (generation != stateGeneration) {
                return@launch
            }
            val current = mutableState.value as? CheckoutReadyUiState ?: return@launch
            when (walletResult) {
                is Ok -> {
                    mutableState.value = current.copy(
                        wallet = walletResult.value,
                        walletUnavailable = false,
                        isCheckoutEnabled = featureFlagProvider.isCheckoutEnabled(),
                        isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                    )
                }

                is Err -> {
                    mutableState.value = current.copy(
                        walletUnavailable = true,
                        isCheckoutEnabled = featureFlagProvider.isCheckoutEnabled(),
                        isWalletTopUpEnabled = featureFlagProvider.isWalletTopUpEnabled(),
                    )
                }
            }
        }
    }

    private suspend fun refreshCartInBackground(
        generation: Long,
    ) {
        if (generation != stateGeneration) {
            return
        }
        when (val cartResult = cartRepository.getCart()) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return
                }
                val latest = mutableState.value as? CheckoutReadyUiState ?: return
                mutableState.value = latest.copy(cart = cartResult.value)
            }

            is Err -> Unit
        }
    }

    private fun ensureWaitingRoomPollingIfNeeded() {
        if (!isScreenStarted) {
            waitingRoomJob?.cancel()
            waitingRoomJob = null
            return
        }
        val current = mutableState.value as? CheckoutReadyUiState ?: return
        val status = current.waitingRoomStatus ?: return
        if (!status.active || status.admitted) {
            waitingRoomJob?.cancel()
            waitingRoomJob = null
            return
        }
        if (waitingRoomJob?.isActive == true) {
            return
        }

        val generation = stateGeneration
        waitingRoomJob = viewModelScope.launch {
            while (isActive && isScreenStarted && generation == stateGeneration) {
                val ready = mutableState.value as? CheckoutReadyUiState ?: break
                val waiting = ready.waitingRoomStatus ?: break
                if (!waiting.active || waiting.admitted) {
                    break
                }
                var remaining = (ready.waitingRoomCountdownSeconds ?: waiting.pollAfterSeconds).coerceAtLeast(1)
                while (remaining > 0 && isActive && isScreenStarted && generation == stateGeneration) {
                    val liveReady = mutableState.value as? CheckoutReadyUiState ?: break
                    mutableState.value = liveReady.copy(waitingRoomCountdownSeconds = remaining)
                    delay(NetworkPolicy.ONE_SECOND_MILLIS.milliseconds)
                    remaining -= 1
                }
                if (!isActive || !isScreenStarted || generation != stateGeneration) {
                    break
                }
                val stillWaiting = pollWaitingRoomOnce(generation)
                if (!stillWaiting) {
                    break
                }
            }
            waitingRoomJob = null
        }
    }

    private suspend fun pollWaitingRoomOnce(
        generation: Long,
    ): Boolean {
        return when (val result = checkoutRepository.pollWaitingRoom()) {
            is Ok -> {
                if (generation != stateGeneration) {
                    return false
                }
                val latest = mutableState.value as? CheckoutReadyUiState ?: return false
                val status = result.value
                if (!status.active || status.admitted) {
                    mutableState.value = latest.copy(
                        waitingRoomStatus = null,
                        waitingRoomCountdownSeconds = null,
                    )
                    false
                } else {
                    mutableState.value = latest.copy(
                        waitingRoomStatus = status,
                        waitingRoomCountdownSeconds = status.pollAfterSeconds,
                    )
                    true
                }
            }

            is Err -> {
                if (generation != stateGeneration) {
                    return false
                }
                val latest = mutableState.value as? CheckoutReadyUiState ?: return false
                mutableState.value = latest.copy(
                    waitingRoomCountdownSeconds = latest.waitingRoomStatus?.pollAfterSeconds
                        ?: NetworkPolicy.DEFAULT_WAITING_ROOM_POLL_SECONDS,
                )
                true
            }
        }
    }

    companion object {
        private const val QUOTE_DEBOUNCE_MILLIS = 450L
    }
}
