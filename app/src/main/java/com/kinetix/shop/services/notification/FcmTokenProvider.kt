package com.kinetix.shop.services.notification

interface FcmTokenProvider {
    fun isPushConfigured(): Boolean

    suspend fun fetchCurrentToken(): String?

    suspend fun refreshTokenAfterGone(): String?
}
