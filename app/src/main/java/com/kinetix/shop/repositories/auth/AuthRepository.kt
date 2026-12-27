package com.kinetix.shop.repositories.auth

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.auth.SignInOutcome
import com.kinetix.shop.models.auth.StoredSession

interface AuthRepository {
    suspend fun register(
        email: String,
        password: String,
        turnstileToken: String? = null,
    ): Result<StoredSession>

    suspend fun signIn(
        email: String,
        password: String,
        turnstileToken: String? = null,
    ): Result<SignInOutcome>

    suspend fun verifyTwoFactor(
        challengeToken: String,
        code: String,
    ): Result<StoredSession>
}
