package com.kinetix.shop.fakes

import com.kinetix.shop.models.notification.PushTokenState
import com.kinetix.shop.services.notification.FcmTokenStore

class FakeFcmTokenStore(
    initialState: PushTokenState = PushTokenState(),
) : FcmTokenStore {
    var state: PushTokenState = initialState

    override fun getToken(): String? {
        return state.currentToken
    }

    override fun saveToken(
        token: String,
    ) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return
        }
        state = if (state.registeredToken != null &&
            state.registeredToken != trimmed &&
            state.registeredPrincipalId != null
        ) {
            state.copy(
                currentToken = trimmed,
                pendingForgetToken = state.registeredToken,
                pendingForgetPrincipalId = state.registeredPrincipalId,
            )
        } else {
            state.copy(currentToken = trimmed)
        }
    }

    override fun clearToken() {
        state = state.copy(currentToken = null)
    }

    override suspend fun readState(): PushTokenState {
        return state
    }

    override suspend fun writeState(
        state: PushTokenState,
    ) {
        this.state = state
    }
}
