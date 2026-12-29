package com.kinetix.shop.services.notification

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.dto.notification.ForgetDeviceRequestDto
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.services.remote.NotificationApiService
import com.kinetix.shop.services.telemetry.CrashReporter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@Singleton
class DefaultPushDeviceForgetter @Inject constructor(
    private val apiService: NotificationApiService,
    private val safeApiCaller: SafeApiCaller,
    private val fcmTokenStore: FcmTokenStore,
    private val errorClassifier: NotificationErrorClassifier,
    private val crashReporter: CrashReporter,
) : PushDeviceForgetter {
    override suspend fun forgetBeforeSignOut(
        session: StoredSession,
    ) {
        val state = try {
            fcmTokenStore.readState()
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            return
        }

        val principalId = session.principalId
        val tokensToForget = linkedSetOf<String>()
        if (state.pendingForgetToken != null && state.pendingForgetPrincipalId == principalId) {
            tokensToForget.add(state.pendingForgetToken)
        }
        if (state.registeredToken != null && state.registeredPrincipalId == principalId) {
            tokensToForget.add(state.registeredToken)
        }
        if (state.pendingVerificationToken != null && state.pendingVerificationPrincipalId == principalId) {
            tokensToForget.add(state.pendingVerificationToken)
        }
        if (tokensToForget.isEmpty() && state.currentToken != null) {
            val ownerUnknownOrSame = state.registeredPrincipalId == null ||
                state.registeredPrincipalId == principalId
            if (ownerUnknownOrSame) {
                tokensToForget.add(state.currentToken)
            }
        }

        if (tokensToForget.isEmpty()) {
            return
        }

        var updatedState = state
        for (token in tokensToForget) {
            val outcome = withTimeoutOrNull(NetworkPolicy.NOTIFICATION_FORGET_TIMEOUT_MILLIS.milliseconds) {
                sendForget(session.accessToken, token)
            }
            if (outcome is Ok) {
                updatedState = clearConfirmedTokenFromState(
                    state = updatedState,
                    forgottenToken = token,
                )
            } else {
                crashReporter.recordBreadcrumb(
                    category = "fcm",
                    message = "forget_device_unconfirmed",
                )
            }
        }

        if (updatedState != state) {
            try {
                fcmTokenStore.writeState(updatedState)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
            }
        }
    }

    override suspend fun forgetStaleToken(
        session: StoredSession,
        staleToken: String,
    ): Result<UnitSentinel> {
        val trimmed = staleToken.trim()
        if (trimmed.isEmpty()) {
            return Ok(UnitSentinel)
        }
        val result = sendForget(session.accessToken, trimmed)
        if (result is Ok) {
            val state = fcmTokenStore.readState()
            val cleaned = if (state.pendingForgetToken == trimmed) {
                state.copy(
                    pendingForgetToken = null,
                    pendingForgetPrincipalId = null,
                )
            } else {
                state
            }
            if (cleaned != state) {
                fcmTokenStore.writeState(cleaned)
            }
        }
        return result
    }

    private suspend fun sendForget(
        accessToken: String,
        deviceToken: String,
    ): Result<UnitSentinel> {
        return safeApiCaller.executeNoContent(
            call = {
                apiService.forgetDevice(
                    bearerToken = "Bearer $accessToken",
                    request = ForgetDeviceRequestDto(
                        deviceToken = deviceToken,
                    ),
                )
            },
            onErrorOverride = errorClassifier::classify,
        )
    }

    private fun clearConfirmedTokenFromState(
        state: com.kinetix.shop.models.notification.PushTokenState,
        forgottenToken: String,
    ): com.kinetix.shop.models.notification.PushTokenState {
        var next = state
        if (next.registeredToken == forgottenToken) {
            next = next.copy(
                registeredToken = null,
                registeredPrincipalId = null,
            )
        }
        if (next.pendingForgetToken == forgottenToken) {
            next = next.copy(
                pendingForgetToken = null,
                pendingForgetPrincipalId = null,
            )
        }
        if (next.pendingVerificationToken == forgottenToken) {
            next = next.copy(
                pendingVerificationToken = null,
                pendingVerificationPrincipalId = null,
                pendingVerificationExpiresAtIso = null,
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtIso = null,
            )
        }
        return next
    }
}
