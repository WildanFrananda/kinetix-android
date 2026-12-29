package com.kinetix.shop.fakes

import com.kinetix.shop.dto.notification.ForgetDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceResponseDto
import com.kinetix.shop.dto.notification.VerifyDeviceRequestDto
import com.kinetix.shop.services.remote.NotificationApiService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

class FakeNotificationApiService : NotificationApiService {
    var registerHandler: suspend (String, RegisterDeviceRequestDto) -> Response<RegisterDeviceResponseDto> = { _, _ ->
        Response.success(RegisterDeviceResponseDto(registered = true, alreadyRegistered = false))
    }
    var verifyHandler: suspend (String, VerifyDeviceRequestDto) -> Response<RegisterDeviceResponseDto> = { _, _ ->
        Response.success(RegisterDeviceResponseDto(registered = true, alreadyRegistered = false))
    }
    var forgetHandler: suspend (String, ForgetDeviceRequestDto) -> Response<Unit> = { _, _ ->
        Response.success(204, Unit)
    }

    val registerRequests = mutableListOf<Pair<String, RegisterDeviceRequestDto>>()
    val verifyRequests = mutableListOf<Pair<String, VerifyDeviceRequestDto>>()
    val forgetRequests = mutableListOf<Pair<String, ForgetDeviceRequestDto>>()

    override suspend fun registerDevice(
        bearerToken: String,
        request: RegisterDeviceRequestDto,
    ): Response<RegisterDeviceResponseDto> {
        registerRequests.add(bearerToken to request)
        return registerHandler(bearerToken, request)
    }

    override suspend fun verifyDevice(
        bearerToken: String,
        request: VerifyDeviceRequestDto,
    ): Response<RegisterDeviceResponseDto> {
        verifyRequests.add(bearerToken to request)
        return verifyHandler(bearerToken, request)
    }

    override suspend fun forgetDevice(
        bearerToken: String,
        request: ForgetDeviceRequestDto,
    ): Response<Unit> {
        forgetRequests.add(bearerToken to request)
        return forgetHandler(bearerToken, request)
    }

    fun errorJson(
        status: Int,
        body: String,
    ): Response<RegisterDeviceResponseDto> {
        return Response.error(
            status,
            body.toResponseBody("application/json".toMediaType()),
        )
    }
}
