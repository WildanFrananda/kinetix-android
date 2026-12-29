package com.kinetix.shop.services.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path

interface NotaryApiService {
    @GET("api/v1/proofs/liabilities/{epoch}")
    suspend fun getLiabilityProofs(
        @Header("Authorization") bearerToken: String,
        @Path("epoch") epoch: String,
    ): Response<ResponseBody>

    @GET("api/v1/proofs/evidence/orders/{order}")
    suspend fun getOrderEvidenceProofs(
        @Header("Authorization") bearerToken: String,
        @Path("order") orderNumber: String,
    ): Response<ResponseBody>

    @GET("api/v1/proofs/evidence/reviews/{review}")
    suspend fun getReviewEvidenceProofs(
        @Header("Authorization") bearerToken: String,
        @Path("review") reviewId: String,
    ): Response<ResponseBody>
}
