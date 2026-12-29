package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpAdminFeeType
import com.kinetix.shop.models.wallet.TopUpHistoryPage
import com.kinetix.shop.models.wallet.TopUpMethodPolicy
import com.kinetix.shop.models.wallet.TopUpPaymentMethod
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TopUpStatus
import com.kinetix.shop.models.wallet.TrackedTopUpItem
import com.kinetix.shop.models.wallet.VirtualAccountBank
import com.kinetix.shop.repositories.wallet.WalletRepository
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList

class FakeWalletRepository : WalletRepository {
    var balanceResult: Result<CustomerWallet> = Ok(
        CustomerWallet(
            id = 1L,
            ownerPrincipalId = PrincipalId("buyer-1"),
            exists = true,
            availableBalance = BigDecimal("500000.00"),
            heldOrPendingBalance = BigDecimal.ZERO,
            currency = "IDR",
        )
    )
    var policyResult: Result<TopUpPolicy> = Ok(
        TopUpPolicy(
            currency = "IDR",
            maximumAmount = BigDecimal("2000000.00"),
            maximumWalletBalance = BigDecimal("2000000.00"),
            maximumPendingCount = 1,
            activePendingCount = 0L,
            activePendingReferenceNumber = null,
            methods = persistentMapOf(
                TopUpPaymentMethod.MIDTRANS_VA to TopUpMethodPolicy(
                    method = TopUpPaymentMethod.MIDTRANS_VA,
                    minimumAmount = BigDecimal("20000.00"),
                    adminFeeType = TopUpAdminFeeType.FLAT,
                    adminFeeAmount = BigDecimal("4500.00"),
                    adminFeeBps = 0,
                    expiryMinutes = 120,
                    supportedBanks = VirtualAccountBank.entries.toImmutableList(),
                ),
                TopUpPaymentMethod.MIDTRANS_QRIS to TopUpMethodPolicy(
                    method = TopUpPaymentMethod.MIDTRANS_QRIS,
                    minimumAmount = BigDecimal("1000.00"),
                    adminFeeType = TopUpAdminFeeType.PERCENTAGE_BPS_CEIL,
                    adminFeeAmount = BigDecimal.ZERO,
                    adminFeeBps = 70,
                    expiryMinutes = 15,
                    supportedBanks = persistentListOf(),
                ),
            ),
        )
    )
    var trackedTopUpsResult: Result<List<TrackedTopUpItem>> = Ok(emptyList())
    var topUpHistoryHandler: suspend (Int, Int, TopUpStatus?) -> Result<TopUpHistoryPage> =
        { page, pageSize, _ ->
            Ok(
                TopUpHistoryPage(
                    items = persistentListOf(),
                    page = page,
                    pageSize = pageSize,
                    totalCount = 0L,
                )
            )
        }
    var startTopUpHandler: suspend (CreateTopUpInput) -> Result<TopUpRecord> = {
        Err(NotFoundFailure("UNCONFIGURED"))
    }
    var retryPendingTopUpHandler: suspend (IdempotencyKey) -> Result<TopUpRecord> = {
        Err(NotFoundFailure("UNCONFIGURED"))
    }
    var dismissPendingTopUpHandler: suspend (IdempotencyKey) -> Result<UnitSentinel> = {
        Ok(UnitSentinel)
    }
    var refreshStatusHandler: suspend (TopUpReference, IdempotencyKey?) -> Result<TopUpRecord> = { _, _ ->
        Err(NotFoundFailure("TOP_UP_NOT_FOUND"))
    }
    var cancelTopUpHandler: suspend (TopUpReference, IdempotencyKey?) -> Result<TopUpRecord> = { _, _ ->
        Err(NotFoundFailure("TOP_UP_NOT_FOUND"))
    }

    var balanceCallCount: Int = 0
    var policyCallCount: Int = 0
    val startTopUpInputs = mutableListOf<CreateTopUpInput>()
    val retriedKeys = mutableListOf<IdempotencyKey>()
    val dismissedKeys = mutableListOf<IdempotencyKey>()
    val refreshedStatusRefs = mutableListOf<TopUpReference>()
    val cancelledRefs = mutableListOf<TopUpReference>()

    override suspend fun getWalletBalance(): Result<CustomerWallet> {
        balanceCallCount += 1
        return balanceResult
    }

    override suspend fun getTopUpPolicy(): Result<TopUpPolicy> {
        policyCallCount += 1
        return policyResult
    }

    override suspend fun listTrackedTopUps(): Result<List<TrackedTopUpItem>> {
        return trackedTopUpsResult
    }

    override suspend fun listTopUpHistory(
        page: Int,
        pageSize: Int,
        status: TopUpStatus?,
    ): Result<TopUpHistoryPage> {
        return topUpHistoryHandler(page, pageSize, status)
    }

    override suspend fun startTopUp(
        input: CreateTopUpInput,
    ): Result<TopUpRecord> {
        startTopUpInputs.add(input)
        return startTopUpHandler(input)
    }

    override suspend fun retryPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<TopUpRecord> {
        retriedKeys.add(idempotencyKey)
        return retryPendingTopUpHandler(idempotencyKey)
    }

    override suspend fun dismissPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        dismissedKeys.add(idempotencyKey)
        return dismissPendingTopUpHandler(idempotencyKey)
    }

    override suspend fun refreshTopUpStatus(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey?,
    ): Result<TopUpRecord> {
        refreshedStatusRefs.add(referenceNumber)
        return refreshStatusHandler(referenceNumber, idempotencyKey)
    }

    override suspend fun cancelTopUp(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey?,
    ): Result<TopUpRecord> {
        cancelledRefs.add(referenceNumber)
        return cancelTopUpHandler(referenceNumber, idempotencyKey)
    }
}
