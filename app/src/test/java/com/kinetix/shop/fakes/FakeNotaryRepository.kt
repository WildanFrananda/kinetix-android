package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notary.EvidenceProofsBundle
import com.kinetix.shop.models.notary.LiabilityProofsBundle
import com.kinetix.shop.repositories.notary.NotaryRepository

class FakeNotaryRepository : NotaryRepository {
    var liabilityHandler: suspend (String) -> Result<LiabilityProofsBundle> = {
        Err(UnavailableFailure("NOT_CONFIGURED", null))
    }
    var orderEvidenceHandler: suspend (String) -> Result<EvidenceProofsBundle> = {
        Err(UnavailableFailure("NOT_CONFIGURED", null))
    }
    var reviewEvidenceHandler: suspend (String) -> Result<EvidenceProofsBundle> = {
        Err(UnavailableFailure("NOT_CONFIGURED", null))
    }

    val requestedEpochs = mutableListOf<String>()
    val requestedOrders = mutableListOf<String>()
    val requestedReviews = mutableListOf<String>()

    override suspend fun getLiabilityProofs(
        epoch: String,
    ): Result<LiabilityProofsBundle> {
        requestedEpochs.add(epoch)
        return liabilityHandler(epoch)
    }

    override suspend fun getOrderEvidenceProofs(
        orderNumber: String,
    ): Result<EvidenceProofsBundle> {
        requestedOrders.add(orderNumber)
        return orderEvidenceHandler(orderNumber)
    }

    override suspend fun getReviewEvidenceProofs(
        reviewId: String,
    ): Result<EvidenceProofsBundle> {
        requestedReviews.add(reviewId)
        return reviewEvidenceHandler(reviewId)
    }
}
