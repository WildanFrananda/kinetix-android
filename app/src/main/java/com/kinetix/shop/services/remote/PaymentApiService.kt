package com.kinetix.shop.services.remote

import com.kinetix.shop.dto.wallet.TopUpPolicyResponseDto
import com.kinetix.shop.dto.wallet.TopUpResponseDto
import com.kinetix.shop.dto.wallet.WalletBalanceResponseDto
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

interface PaymentApiService {
    @GET("api/v1/payment/wallet/customer/balance")
    suspend fun getCustomerWalletBalance(
        @Header("Authorization") bearerToken: String,
    ): Response<WalletBalanceResponseDto>

    @GET("api/v1/payment/wallet/customer/topup/policy")
    suspend fun getCustomerTopUpPolicy(
        @Header("Authorization") bearerToken: String,
    ): Response<TopUpPolicyResponseDto>

    @POST("api/v1/payment/wallet/customer/topup")
    suspend fun createCustomerTopUp(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body requestBody: RequestBody,
    ): Response<TopUpResponseDto>

    @GET("api/v1/payment/wallet/customer/topup/{referenceNumber}")
    suspend fun getCustomerTopUpStatus(
        @Header("Authorization") bearerToken: String,
        @Path("referenceNumber") referenceNumber: String,
    ): Response<TopUpResponseDto>

    @POST("api/v1/payment/wallet/customer/topup/{referenceNumber}/cancel")
    suspend fun cancelCustomerTopUp(
        @Header("Authorization") bearerToken: String,
        @Path("referenceNumber") referenceNumber: String,
    ): Response<TopUpResponseDto>
}
