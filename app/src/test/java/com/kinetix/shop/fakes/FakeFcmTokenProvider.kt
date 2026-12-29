package com.kinetix.shop.fakes

import com.kinetix.shop.services.notification.FcmTokenProvider

class FakeFcmTokenProvider(
    var configured: Boolean = true,
    var currentToken: String? = "f7Kq2mXr0Ts:APA91bG3exampleToken",
    var refreshedToken: String? = "freshTokenAfterGone:APA91bNewToken",
) : FcmTokenProvider {
    var fetchCalls: Int = 0
    var refreshCalls: Int = 0

    override fun isPushConfigured(): Boolean {
        return configured
    }

    override suspend fun fetchCurrentToken(): String? {
        fetchCalls += 1
        return if (configured) currentToken else null
    }

    override suspend fun refreshTokenAfterGone(): String? {
        refreshCalls += 1
        if (!configured) {
            return null
        }
        currentToken = refreshedToken
        return refreshedToken
    }
}
