package com.kinetix.shop.fakes

import com.kinetix.shop.dto.wallet.TopUpHistoryResponseDto
import com.kinetix.shop.dto.wallet.TopUpPolicyResponseDto
import com.kinetix.shop.dto.wallet.TopUpResponseDto
import com.kinetix.shop.dto.wallet.WalletBalanceResponseDto
import com.kinetix.shop.services.remote.PaymentApiService
import okhttp3.RequestBody
import okio.Buffer
import retrofit2.Response

class FakePaymentApiService : PaymentApiService {
    var balanceHandler: suspend (String) -> Response<WalletBalanceResponseDto> = {
        throw IllegalStateException("Unexpected getCustomerWalletBalance call")
    }
    var policyHandler: suspend (String) -> Response<TopUpPolicyResponseDto> = {
        throw IllegalStateException("Unexpected getCustomerTopUpPolicy call")
    }
    var createTopUpHandler: suspend (String, String, String) -> Response<TopUpResponseDto> = { _, _, _ ->
        throw IllegalStateException("Unexpected createCustomerTopUp call")
    }
    var topUpStatusHandler: suspend (String, String) -> Response<TopUpResponseDto> = { _, _ ->
        throw IllegalStateException("Unexpected getCustomerTopUpStatus call")
    }
    var cancelTopUpHandler: suspend (String, String) -> Response<TopUpResponseDto> = { _, _ ->
        throw IllegalStateException("Unexpected cancelCustomerTopUp call")
    }
    var listTopUpsHandler: suspend (String, Int, Int, String?) -> Response<TopUpHistoryResponseDto> =
        { _, page, pageSize, _ ->
            Response.success(
                TopUpHistoryResponseDto(
                    items = emptyList(),
                    page = page,
                    pageSize = pageSize,
                    totalCount = 0L,
                )
            )
        }

    val balanceCalls = mutableListOf<String>()
    val policyCalls = mutableListOf<String>()
    val createTopUpCalls = mutableListOf<Triple<String, String, String>>()
    val topUpStatusCalls = mutableListOf<Pair<String, String>>()
    val cancelTopUpCalls = mutableListOf<Pair<String, String>>()

    override suspend fun getCustomerWalletBalance(
        bearerToken: String,
    ): Response<WalletBalanceResponseDto> {
        balanceCalls.add(bearerToken)
        return balanceHandler(bearerToken)
    }

    override suspend fun getCustomerTopUpPolicy(
        bearerToken: String,
    ): Response<TopUpPolicyResponseDto> {
        policyCalls.add(bearerToken)
        return policyHandler(bearerToken)
    }

    override suspend fun createCustomerTopUp(
        bearerToken: String,
        idempotencyKey: String,
        requestBody: RequestBody,
    ): Response<TopUpResponseDto> {
        val buffer = Buffer()
        requestBody.writeTo(buffer)
        val rawBody = buffer.readUtf8()
        createTopUpCalls.add(Triple(bearerToken, idempotencyKey, rawBody))
        return createTopUpHandler(bearerToken, idempotencyKey, rawBody)
    }

    override suspend fun getCustomerTopUpStatus(
        bearerToken: String,
        referenceNumber: String,
    ): Response<TopUpResponseDto> {
        topUpStatusCalls.add(bearerToken to referenceNumber)
        return topUpStatusHandler(bearerToken, referenceNumber)
    }

    override suspend fun cancelCustomerTopUp(
        bearerToken: String,
        referenceNumber: String,
    ): Response<TopUpResponseDto> {
        cancelTopUpCalls.add(bearerToken to referenceNumber)
        return cancelTopUpHandler(bearerToken, referenceNumber)
    }

    override suspend fun listCustomerTopUps(
        bearerToken: String,
        page: Int,
        pageSize: Int,
        status: String?,
    ): Response<TopUpHistoryResponseDto> {
        return listTopUpsHandler(bearerToken, page, pageSize, status)
    }
}
