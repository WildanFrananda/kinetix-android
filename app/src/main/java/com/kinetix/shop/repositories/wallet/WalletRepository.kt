package com.kinetix.shop.repositories.wallet

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.TopUpReference
import com.kinetix.shop.models.wallet.CreateTopUpInput
import com.kinetix.shop.models.wallet.CustomerWallet
import com.kinetix.shop.models.wallet.TopUpPolicy
import com.kinetix.shop.models.wallet.TopUpRecord
import com.kinetix.shop.models.wallet.TrackedTopUpItem

interface WalletRepository {
    suspend fun getWalletBalance(): Result<CustomerWallet>

    suspend fun getTopUpPolicy(): Result<TopUpPolicy>

    suspend fun listTrackedTopUps(): Result<List<TrackedTopUpItem>>

    suspend fun startTopUp(
        input: CreateTopUpInput,
    ): Result<TopUpRecord>

    suspend fun retryPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<TopUpRecord>

    suspend fun dismissPendingTopUp(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel>

    suspend fun refreshTopUpStatus(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey? = null,
    ): Result<TopUpRecord>

    suspend fun cancelTopUp(
        referenceNumber: TopUpReference,
        idempotencyKey: IdempotencyKey? = null,
    ): Result<TopUpRecord>
}
