package com.kinetix.shop.repositories.notary

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notary.EvidenceProofsBundle
import com.kinetix.shop.models.notary.LiabilityProofsBundle

interface NotaryRepository {
    suspend fun getLiabilityProofs(
        epoch: String,
    ): Result<LiabilityProofsBundle>

    suspend fun getOrderEvidenceProofs(
        orderNumber: String,
    ): Result<EvidenceProofsBundle>

    suspend fun getReviewEvidenceProofs(
        reviewId: String,
    ): Result<EvidenceProofsBundle>
}
