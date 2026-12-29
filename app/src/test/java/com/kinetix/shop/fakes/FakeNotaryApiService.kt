package com.kinetix.shop.fakes

import com.kinetix.shop.services.remote.NotaryApiService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

class FakeNotaryApiService : NotaryApiService {
    var liabilityHandler: suspend (String, String) -> Response<ResponseBody> = { _, _ ->
        Response.error(503, """{"error":"unavailable"}""".toResponseBody("application/json".toMediaType()))
    }
    var orderEvidenceHandler: suspend (String, String) -> Response<ResponseBody> = { _, _ ->
        Response.error(503, """{"error":"unavailable"}""".toResponseBody("application/json".toMediaType()))
    }
    var reviewEvidenceHandler: suspend (String, String) -> Response<ResponseBody> = { _, _ ->
        Response.error(503, """{"error":"unavailable"}""".toResponseBody("application/json".toMediaType()))
    }

    val requestedEpochs = mutableListOf<String>()
    val requestedOrders = mutableListOf<String>()
    val requestedReviews = mutableListOf<String>()

    override suspend fun getLiabilityProofs(
        bearerToken: String,
        epoch: String,
    ): Response<ResponseBody> {
        requestedEpochs.add(epoch)
        return liabilityHandler(bearerToken, epoch)
    }

    override suspend fun getOrderEvidenceProofs(
        bearerToken: String,
        orderNumber: String,
    ): Response<ResponseBody> {
        requestedOrders.add(orderNumber)
        return orderEvidenceHandler(bearerToken, orderNumber)
    }

    override suspend fun getReviewEvidenceProofs(
        bearerToken: String,
        reviewId: String,
    ): Response<ResponseBody> {
        requestedReviews.add(reviewId)
        return reviewEvidenceHandler(bearerToken, reviewId)
    }
}
