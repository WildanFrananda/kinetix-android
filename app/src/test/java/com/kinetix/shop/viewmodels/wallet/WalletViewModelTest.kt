package com.kinetix.shop.viewmodels.wallet

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeFeatureFlagProvider
import com.kinetix.shop.fakes.FakeWalletRepository
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpHistoryItem
import com.kinetix.shop.models.wallet.TopUpHistoryPage
import com.kinetix.shop.models.wallet.TopUpInstructions
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.state.wallet.WalletBuyerOnlyUiState
import com.kinetix.shop.state.wallet.WalletLoadedUiState
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun pollsPendingTopUpsOnlyWhileForegroundedRefreshesBalanceOnSuccessAndStopsWhenTerminal() = runTest(testDispatcher) {
        val pendingItemOne = TrackedTopUpItem(
            idempotencyKey = IdempotencyKey("k-1"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            requestedAmountRupiah = 150_000L,
            requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
            requestedBank = VirtualAccountBank.BCA,
            referenceNumber = TopUpReference("TOPUP-1"),
            status = TopUpStatus.PENDING,
            liveRecord = null,
            createdAtEpochSeconds = 100L,
            updatedAtEpochSeconds = 100L,
        )
        val pendingItemTwo = TrackedTopUpItem(
            idempotencyKey = IdempotencyKey("k-2"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            requestedAmountRupiah = 50_000L,
            requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
            requestedBank = null,
            referenceNumber = TopUpReference("TOPUP-2"),
            status = TopUpStatus.PENDING,
            liveRecord = null,
            createdAtEpochSeconds = 90L,
            updatedAtEpochSeconds = 90L,
        )

        var pollStep = 0
        val repo = FakeWalletRepository().apply {
            trackedTopUpsResult = Ok(listOf(pendingItemOne, pendingItemTwo))
            refreshStatusHandler = { ref, _ ->
                if (ref == TopUpReference("TOPUP-1")) {
                    pollStep += 1
                    val status = if (pollStep >= 3) TopUpStatus.SUCCESS else TopUpStatus.PENDING
                    if (status == TopUpStatus.SUCCESS) {
                        balanceResult = Ok(
                            CustomerWallet(
                                id = 1L,
                                ownerPrincipalId = PrincipalId("buyer-1"),
                                exists = true,
                                availableBalance = BigDecimal("650000.00"),
                                heldOrPendingBalance = BigDecimal.ZERO,
                                currency = "IDR",
                            )
                        )
                    }
                    Ok(
                        TopUpRecord(
                            referenceNumber = ref,
                            status = status,
                            amount = BigDecimal("150000.00"),
                            adminFee = BigDecimal("4500.00"),
                            totalAmount = BigDecimal("154500.00"),
                            paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                            instructions = if (status == TopUpStatus.PENDING) {
                                TopUpInstructions("BCA", "70012845561937", null, "2026-10-23 12:15:00")
                            } else {
                                null
                            },
                        )
                    )
                } else {
                    val status = if (pollStep >= 3) TopUpStatus.EXPIRED else TopUpStatus.PENDING
                    Ok(
                        TopUpRecord(
                            referenceNumber = ref,
                            status = status,
                            amount = BigDecimal("50000.00"),
                            adminFee = BigDecimal("350.00"),
                            totalAmount = BigDecimal("50350.00"),
                            paymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
                            instructions = null,
                        )
                    )
                }
            }
        }

        val viewModel = WalletViewModel(
            walletRepository = repo,
            featureFlagProvider = FakeFeatureFlagProvider(walletTopUpEnabled = true),
        )
        runCurrent()
        assertEquals(2, repo.refreshedStatusRefs.size)

        advanceTimeBy(NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS * 3)
        runCurrent()
        assertEquals(2, repo.refreshedStatusRefs.size)

        viewModel.onScreenStarted()
        advanceTimeBy(NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS)
        runCurrent()
        assertEquals(4, repo.refreshedStatusRefs.size)

        viewModel.onScreenStopped()
        advanceTimeBy(NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS * 3)
        runCurrent()
        assertEquals(4, repo.refreshedStatusRefs.size)

        viewModel.onScreenStarted()
        runCurrent()
        assertEquals(6, repo.refreshedStatusRefs.size)

        val settled = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(BigDecimal("650000.00"), settled.wallet.availableBalance)
        assertEquals(TopUpStatus.SUCCESS, settled.trackedTopUps[0].status)
        assertEquals(TopUpStatus.EXPIRED, settled.trackedTopUps[1].status)
        assertEquals(3, repo.balanceCallCount)

        advanceTimeBy(NetworkPolicy.TOP_UP_POLL_INTERVAL_MILLIS * 3)
        runCurrent()
        assertEquals(6, repo.refreshedStatusRefs.size)
    }

    @Test
    fun enforcesLivePolicyMinimumDiscoversServerPendingAndHandlesCancelAndNotCancellable() = runTest(testDispatcher) {
        val repo = FakeWalletRepository()
        val initialPolicy = (repo.policyResult as Ok).value
        repo.policyResult = Ok(
            initialPolicy.copy(
                activePendingCount = 1L,
                activePendingReferenceNumber = TopUpReference("TOPUP-SERVER-1"),
            )
        )
        repo.refreshStatusHandler = { ref, _ ->
            Ok(
                TopUpRecord(
                    referenceNumber = ref,
                    status = TopUpStatus.PENDING,
                    amount = BigDecimal("150000.00"),
                    adminFee = BigDecimal("4500.00"),
                    totalAmount = BigDecimal("154500.00"),
                    paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                    instructions = TopUpInstructions("BCA", "70012845561937", null, "2026-10-23 12:15:00"),
                )
            )
        }
        repo.cancelTopUpHandler = { ref, _ ->
            repo.policyResult = Ok(
                initialPolicy.copy(
                    activePendingCount = 0L,
                    activePendingReferenceNumber = null,
                )
            )
            Ok(
                TopUpRecord(
                    referenceNumber = ref,
                    status = TopUpStatus.CANCELLED,
                    amount = BigDecimal("150000.00"),
                    adminFee = BigDecimal("4500.00"),
                    totalAmount = BigDecimal("154500.00"),
                    paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                    instructions = null,
                )
            )
        }

        val viewModel = WalletViewModel(
            walletRepository = repo,
            featureFlagProvider = FakeFeatureFlagProvider(walletTopUpEnabled = true),
        )
        advanceUntilIdle()

        val loaded = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(1, loaded.trackedTopUps.size)
        val discovered = loaded.trackedTopUps.single()
        assertNull(discovered.idempotencyKey)
        assertEquals(TopUpReference("TOPUP-SERVER-1"), discovered.referenceNumber)
        assertEquals(BigDecimal("154500.00"), discovered.liveRecord?.totalAmount)
        assertTrue(loaded.policy!!.isPendingSlotFull)

        viewModel.createTopUp("10000", TopUpPaymentMethod.MIDTRANS_VA, VirtualAccountBank.BCA)
        advanceUntilIdle()
        val belowMinState = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(
            TopUpLimitExceededFailure("TOP_UP_AMOUNT_BELOW_MINIMUM", "20000", null),
            belowMinState.actionFailure,
        )
        assertTrue(repo.startTopUpInputs.isEmpty())

        viewModel.cancelTopUp(
            trackingKey = discovered.trackingKey,
            idempotencyKey = discovered.idempotencyKey,
            referenceNumber = TopUpReference("TOPUP-SERVER-1"),
        )
        advanceUntilIdle()
        val afterCancel = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(TopUpStatus.CANCELLED, afterCancel.trackedTopUps.single().status)
        assertFalse(afterCancel.policy!!.isPendingSlotFull)

        val raceRepo = FakeWalletRepository().apply {
            trackedTopUpsResult = Ok(
                listOf(
                    TrackedTopUpItem(
                        idempotencyKey = IdempotencyKey("k-race"),
                        state = PendingTransactionState.AWAITING_SETTLEMENT,
                        requestedAmountRupiah = 50_000L,
                        requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
                        requestedBank = null,
                        referenceNumber = TopUpReference("TOPUP-RACE"),
                        status = TopUpStatus.PENDING,
                        liveRecord = null,
                        createdAtEpochSeconds = 100L,
                        updatedAtEpochSeconds = 100L,
                    )
                )
            )
            refreshStatusHandler = { ref, _ ->
                Ok(
                    TopUpRecord(
                        referenceNumber = ref,
                        status = TopUpStatus.SUCCESS,
                        amount = BigDecimal("50000.00"),
                        adminFee = BigDecimal("350.00"),
                        totalAmount = BigDecimal("50350.00"),
                        paymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
                        instructions = null,
                    )
                )
            }
            cancelTopUpHandler = { _, _ ->
                balanceResult = Ok(
                    CustomerWallet(
                        id = 1L,
                        ownerPrincipalId = PrincipalId("buyer-1"),
                        exists = true,
                        availableBalance = BigDecimal("550000.00"),
                        heldOrPendingBalance = BigDecimal.ZERO,
                        currency = "IDR",
                    )
                )
                Err(TopUpNotCancellableFailure("TOPUP-RACE", "SUCCESS"))
            }
        }
        val raceVm = WalletViewModel(
            walletRepository = raceRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()
        raceVm.cancelTopUp("k-race", IdempotencyKey("k-race"), TopUpReference("TOPUP-RACE"))
        advanceUntilIdle()
        val afterRace = raceVm.uiState.value as WalletLoadedUiState
        assertEquals(TopUpStatus.SUCCESS, afterRace.trackedTopUps.single().status)
        assertEquals(BigDecimal("550000.00"), afterRace.wallet.availableBalance)
        assertEquals(TopUpNotCancellableFailure("TOPUP-RACE", "SUCCESS"), afterRace.actionFailure)
    }

    @Test
    fun redirectsLimitFailureToPendingTopUpDoesNotAutoReplayUnknownAttemptsAndHonorsFlagAndRole() = runTest(testDispatcher) {
        val unfinished = TrackedTopUpItem(
            idempotencyKey = IdempotencyKey("k-unknown"),
            state = PendingTransactionState.UNKNOWN_OUTCOME,
            requestedAmountRupiah = 200_000L,
            requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
            requestedBank = null,
            referenceNumber = null,
            status = null,
            liveRecord = null,
            createdAtEpochSeconds = 120L,
            updatedAtEpochSeconds = 120L,
        )
        val pendingWithoutInstructions = TrackedTopUpItem(
            idempotencyKey = IdempotencyKey("k-pending-no-instr"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            requestedAmountRupiah = 100_000L,
            requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
            requestedBank = null,
            referenceNumber = TopUpReference("TOPUP-PENDING-NO-INSTR"),
            status = TopUpStatus.PENDING,
            liveRecord = TopUpRecord(
                referenceNumber = TopUpReference("TOPUP-PENDING-NO-INSTR"),
                status = TopUpStatus.PENDING,
                amount = BigDecimal("100000.00"),
                adminFee = BigDecimal("700.00"),
                totalAmount = BigDecimal("100700.00"),
                paymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
                instructions = null,
            ),
            createdAtEpochSeconds = 110L,
            updatedAtEpochSeconds = 110L,
        )
        val pending = TrackedTopUpItem(
            idempotencyKey = IdempotencyKey("k-pending"),
            state = PendingTransactionState.AWAITING_SETTLEMENT,
            requestedAmountRupiah = 300_000L,
            requestedPaymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
            requestedBank = VirtualAccountBank.BRI,
            referenceNumber = TopUpReference("TOPUP-PENDING-1"),
            status = TopUpStatus.PENDING,
            liveRecord = TopUpRecord(
                referenceNumber = TopUpReference("TOPUP-PENDING-1"),
                status = TopUpStatus.PENDING,
                amount = BigDecimal("300000.00"),
                adminFee = BigDecimal("4500.00"),
                totalAmount = BigDecimal("304500.00"),
                paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
                instructions = TopUpInstructions("BRI", "88800112233", null, "2026-10-23 11:00:00"),
            ),
            createdAtEpochSeconds = 100L,
            updatedAtEpochSeconds = 100L,
        )

        val repo = FakeWalletRepository().apply {
            trackedTopUpsResult = Ok(listOf(unfinished, pendingWithoutInstructions, pending))
            refreshStatusHandler = { ref, _ ->
                if (ref == TopUpReference("TOPUP-PENDING-NO-INSTR")) {
                    Ok(pendingWithoutInstructions.liveRecord!!)
                } else {
                    Ok(pending.liveRecord!!)
                }
            }
            startTopUpHandler = {
                Err(TopUpLimitExceededFailure("WALLET_BALANCE_LIMIT_EXCEEDED", "2000000", null))
            }
            retryPendingTopUpHandler = {
                Ok(
                    TopUpRecord(
                        referenceNumber = TopUpReference("TOPUP-FINISHED"),
                        status = TopUpStatus.PENDING,
                        amount = BigDecimal("200000.00"),
                        adminFee = BigDecimal("1400.00"),
                        totalAmount = BigDecimal("201400.00"),
                        paymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
                        instructions = null,
                    )
                )
            }
        }
        val flags = FakeFeatureFlagProvider(walletTopUpEnabled = true)
        val viewModel = WalletViewModel(
            walletRepository = repo,
            featureFlagProvider = flags,
        )
        advanceUntilIdle()

        assertTrue(repo.retriedKeys.isEmpty())

        viewModel.createTopUp("1500000", TopUpPaymentMethod.MIDTRANS_QRIS, null)
        advanceUntilIdle()
        val afterLimit = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(TopUpReference("TOPUP-PENDING-1"), afterLimit.highlightedPendingReference)

        viewModel.retryPendingTopUp(IdempotencyKey("k-unknown"))
        advanceUntilIdle()
        assertEquals(listOf(IdempotencyKey("k-unknown")), repo.retriedKeys)

        flags.walletTopUpEnabled = false
        viewModel.createTopUp("50000", TopUpPaymentMethod.MIDTRANS_QRIS, null)
        advanceUntilIdle()
        val disabledState = viewModel.uiState.value as WalletLoadedUiState
        assertFalse(disabledState.isTopUpEnabled)
        assertEquals(1, repo.startTopUpInputs.size)

        val ledgerFailRepo = FakeWalletRepository().apply {
            trackedTopUpsResult = Err(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE))
        }
        val ledgerFailVm = WalletViewModel(
            walletRepository = ledgerFailRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()
        val ledgerFailState = ledgerFailVm.uiState.value as WalletLoadedUiState
        assertEquals(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE), ledgerFailState.ledgerUnavailableFailure)

        val sellerRepo = FakeWalletRepository().apply {
            balanceResult = Err(ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"))
        }
        val sellerVm = WalletViewModel(
            walletRepository = sellerRepo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()
        assertTrue(sellerVm.uiState.value is WalletBuyerOnlyUiState)
    }

    @Test
    fun loadsAndPaginatesServerTopUpHistoryWithDeduplication() = runTest(testDispatcher) {
        val page1Item = TopUpHistoryItem(
            referenceNumber = TopUpReference("TOPUP-HIST-1"),
            status = TopUpStatus.SUCCESS,
            amount = BigDecimal("100000"),
            adminFee = BigDecimal("4500"),
            totalAmount = BigDecimal("104500"),
            paymentMethod = TopUpPaymentMethod.MIDTRANS_VA,
            bank = VirtualAccountBank.BCA,
            createdAt = "2026-12-28T01:00:00Z",
        )
        val page2Item = TopUpHistoryItem(
            referenceNumber = TopUpReference("TOPUP-HIST-2"),
            status = TopUpStatus.EXPIRED,
            amount = BigDecimal("50000"),
            adminFee = BigDecimal("350"),
            totalAmount = BigDecimal("50350"),
            paymentMethod = TopUpPaymentMethod.MIDTRANS_QRIS,
            bank = null,
            createdAt = "2026-12-27T01:00:00Z",
        )
        val repo = FakeWalletRepository().apply {
            topUpHistoryHandler = { page, pageSize, _ ->
                if (page == 1) {
                    Ok(
                        TopUpHistoryPage(
                            items = persistentListOf(page1Item),
                            page = 1,
                            pageSize = pageSize,
                            totalCount = 21L,
                        )
                    )
                } else {
                    Ok(
                        TopUpHistoryPage(
                            items = persistentListOf(page1Item, page2Item),
                            page = 2,
                            pageSize = pageSize,
                            totalCount = 21L,
                        )
                    )
                }
            }
        }
        val viewModel = WalletViewModel(
            walletRepository = repo,
            featureFlagProvider = FakeFeatureFlagProvider(),
        )
        advanceUntilIdle()

        val loadedPage1 = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(listOf(page1Item), loadedPage1.topUpHistory)
        assertTrue(loadedPage1.hasMoreHistory)

        viewModel.loadMoreTopUpHistory()
        advanceUntilIdle()

        val loadedPage2 = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(listOf(page1Item, page2Item), loadedPage2.topUpHistory)
        assertFalse(loadedPage2.hasMoreHistory)
    }

    @Test
    fun hoistsComposerDraftsFromRoutePrefillPreservesAcrossRefreshClampsBankAndSubmits() = runTest(testDispatcher) {
        val repo = FakeWalletRepository().apply {
            policyResult = Ok(
                TopUpPolicy(
                    currency = "IDR",
                    maximumAmount = BigDecimal("2000000"),
                    maximumWalletBalance = BigDecimal("2000000"),
                    maximumPendingCount = 1,
                    activePendingCount = 0L,
                    activePendingReferenceNumber = null,
                    methods = persistentMapOf(
                        TopUpPaymentMethod.MIDTRANS_VA to TopUpMethodPolicy(
                            method = TopUpPaymentMethod.MIDTRANS_VA,
                            minimumAmount = BigDecimal("20000"),
                            adminFeeType = TopUpAdminFeeType.FLAT,
                            adminFeeAmount = BigDecimal("4500"),
                            adminFeeBps = 0,
                            expiryMinutes = 120,
                            supportedBanks = persistentListOf(
                                VirtualAccountBank.BNI,
                                VirtualAccountBank.BRI,
                            ),
                        ),
                        TopUpPaymentMethod.MIDTRANS_QRIS to TopUpMethodPolicy(
                            method = TopUpPaymentMethod.MIDTRANS_QRIS,
                            minimumAmount = BigDecimal("10000"),
                            adminFeeType = TopUpAdminFeeType.PERCENTAGE_BPS_CEIL,
                            adminFeeAmount = BigDecimal.ZERO,
                            adminFeeBps = 70,
                            expiryMinutes = 30,
                            supportedBanks = persistentListOf(),
                        ),
                    ),
                )
            )
            startTopUpHandler = { input ->
                Ok(
                    TopUpRecord(
                        referenceNumber = TopUpReference("TOPUP-HOISTED"),
                        status = TopUpStatus.PENDING,
                        amount = BigDecimal.valueOf(input.amountRupiah),
                        adminFee = BigDecimal("4500"),
                        totalAmount = BigDecimal.valueOf(input.amountRupiah + 4500L),
                        paymentMethod = input.paymentMethod,
                        instructions = null,
                    )
                )
            }
        }
        val handle = SavedStateHandle(mapOf("prefillAmountRupiah" to 75_000L))
        val viewModel = WalletViewModel(
            walletRepository = repo,
            featureFlagProvider = FakeFeatureFlagProvider(walletTopUpEnabled = true),
            savedStateHandle = handle,
        )
        advanceUntilIdle()

        val initial = viewModel.uiState.value as WalletLoadedUiState
        assertEquals("75000", initial.amountInput)
        assertEquals(TopUpPaymentMethod.MIDTRANS_VA, initial.selectedMethod)
        assertEquals(VirtualAccountBank.BNI, initial.resolvedSelectedBank)

        viewModel.onAmountChanged("")
        viewModel.submitTopUp()
        val invalidState = viewModel.uiState.value as WalletLoadedUiState
        assertEquals(
            ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID),
            invalidState.actionFailure,
        )

        viewModel.onSelectPresetAmount(100_000L)
        viewModel.onSelectBank(VirtualAccountBank.BRI)
        val afterDraftEdit = viewModel.uiState.value as WalletLoadedUiState
        assertNull(afterDraftEdit.actionFailure)
        assertEquals("100000", afterDraftEdit.amountInput)
        assertEquals(VirtualAccountBank.BRI, afterDraftEdit.resolvedSelectedBank)

        viewModel.refresh()
        advanceUntilIdle()
        val afterRefresh = viewModel.uiState.value as WalletLoadedUiState
        assertEquals("100000", afterRefresh.amountInput)
        assertEquals(TopUpPaymentMethod.MIDTRANS_VA, afterRefresh.selectedMethod)
        assertEquals(VirtualAccountBank.BRI, afterRefresh.resolvedSelectedBank)

        viewModel.submitTopUp()
        advanceUntilIdle()
        assertEquals(1, repo.startTopUpInputs.size)
        assertEquals(100_000L, repo.startTopUpInputs.first().amountRupiah)
        assertEquals(TopUpPaymentMethod.MIDTRANS_VA, repo.startTopUpInputs.first().paymentMethod)
        assertEquals(VirtualAccountBank.BRI, repo.startTopUpInputs.first().bank)

        viewModel.prefillAmount(125_000L)
        viewModel.onSelectMethod(TopUpPaymentMethod.MIDTRANS_QRIS)
        viewModel.submitTopUp()
        advanceUntilIdle()
        assertEquals(2, repo.startTopUpInputs.size)
        assertEquals(125_000L, repo.startTopUpInputs[1].amountRupiah)
        assertEquals(TopUpPaymentMethod.MIDTRANS_QRIS, repo.startTopUpInputs[1].paymentMethod)
        assertNull(repo.startTopUpInputs[1].bank)
    }
}
