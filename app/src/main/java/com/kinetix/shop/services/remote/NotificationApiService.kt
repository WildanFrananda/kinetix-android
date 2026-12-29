package com.kinetix.shop.services.remote

import com.kinetix.shop.dto.notification.ForgetDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceRequestDto
import com.kinetix.shop.dto.notification.RegisterDeviceResponseDto
import com.kinetix.shop.dto.notification.VerifyDeviceRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.Header
import retrofit2.http.POST

interface NotificationApiService {
    @POST("api/v1/notifications/devices")
    suspend fun registerDevice(
        @Header("Authorization") bearerToken: String,
        @Body request: RegisterDeviceRequestDto,
    ): Response<RegisterDeviceResponseDto>

    @POST("api/v1/notifications/devices/verify")
    suspend fun verifyDevice(
        @Header("Authorization") bearerToken: String,
        @Body request: VerifyDeviceRequestDto,
    ): Response<RegisterDeviceResponseDto>

    @HTTP(method = "DELETE", path = "api/v1/notifications/devices", hasBody = true)
    suspend fun forgetDevice(
        @Header("Authorization") bearerToken: String,
        @Body request: ForgetDeviceRequestDto,
    ): Response<Unit>
}
