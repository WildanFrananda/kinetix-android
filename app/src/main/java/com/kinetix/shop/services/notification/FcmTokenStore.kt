package com.kinetix.shop.services.notification

import com.kinetix.shop.models.notification.PushTokenState

interface FcmTokenStore {
    fun getToken(): String?

    fun saveToken(
        token: String,
    )

    fun clearToken()

    suspend fun readState(): PushTokenState

    suspend fun writeState(
        state: PushTokenState,
    )
}
