package com.kinetix.shop.services.notification

import android.content.Context
import androidx.core.content.edit
import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.PushTokenState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class SharedPreferencesFcmTokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FcmTokenStore {
    override fun getToken(): String? {
        return prefs().getString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    override fun saveToken(
        token: String,
    ) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return
        }
        val current = readStateBlocking()
        val updated = if (current.registeredToken != null &&
            current.registeredToken != trimmed &&
            current.registeredPrincipalId != null
        ) {
            current.copy(
                currentToken = trimmed,
                pendingForgetToken = current.registeredToken,
                pendingForgetPrincipalId = current.registeredPrincipalId,
            )
        } else {
            current.copy(currentToken = trimmed)
        }
        writeStateBlocking(updated)
    }

    override fun clearToken() {
        val current = readStateBlocking()
        writeStateBlocking(current.copy(currentToken = null))
    }

    override suspend fun readState(): PushTokenState {
        return withContext(ioDispatcher) {
            readStateBlocking()
        }
    }

    override suspend fun writeState(
        state: PushTokenState,
    ) {
        withContext(ioDispatcher) {
            writeStateBlocking(state)
        }
    }

    private fun readStateBlocking(): PushTokenState {
        val p = prefs()
        val retryAfter = if (p.contains(KEY_RETRY_AFTER_EPOCH_SECONDS)) {
            p.getLong(KEY_RETRY_AFTER_EPOCH_SECONDS, 0L).takeIf { it > 0L }
        } else {
            null
        }
        return PushTokenState(
            currentToken = p.getString(KEY_FCM_TOKEN, null)?.takeIf { it.isNotBlank() },
            registeredToken = p.getString(KEY_REGISTERED_TOKEN, null)?.takeIf { it.isNotBlank() },
            registeredPrincipalId = p.getString(KEY_REGISTERED_PRINCIPAL, null)
                ?.takeIf { it.isNotBlank() }
                ?.let { PrincipalId(it) },
            pendingForgetToken = p.getString(KEY_PENDING_FORGET_TOKEN, null)?.takeIf { it.isNotBlank() },
            pendingForgetPrincipalId = p.getString(KEY_PENDING_FORGET_PRINCIPAL, null)
                ?.takeIf { it.isNotBlank() }
                ?.let { PrincipalId(it) },
            pendingVerificationToken = p.getString(KEY_PENDING_VERIFICATION_TOKEN, null)
                ?.takeIf { it.isNotBlank() },
            pendingVerificationPrincipalId = p.getString(KEY_PENDING_VERIFICATION_PRINCIPAL, null)
                ?.takeIf { it.isNotBlank() }
                ?.let { PrincipalId(it) },
            pendingVerificationExpiresAtIso = p.getString(KEY_PENDING_VERIFICATION_EXPIRES_AT, null)
                ?.takeIf { it.isNotBlank() },
            pendingChallengeNonce = p.getString(KEY_PENDING_CHALLENGE_NONCE, null)
                ?.takeIf { it.isNotBlank() },
            pendingChallengeExpiresAtIso = p.getString(KEY_PENDING_CHALLENGE_EXPIRES_AT, null)
                ?.takeIf { it.isNotBlank() },
            lastRejectedNonce = p.getString(KEY_LAST_REJECTED_NONCE, null)?.takeIf { it.isNotBlank() },
            retryAfterEpochSeconds = retryAfter,
            permissionRequestedOnce = p.getBoolean(KEY_PERMISSION_REQUESTED_ONCE, false),
        )
    }

    private fun writeStateBlocking(
        state: PushTokenState,
    ) {
        prefs().edit {
            putOrRemove(this, KEY_FCM_TOKEN, state.currentToken)
            putOrRemove(this, KEY_REGISTERED_TOKEN, state.registeredToken)
            putOrRemove(this, KEY_REGISTERED_PRINCIPAL, state.registeredPrincipalId?.value)
            putOrRemove(this, KEY_PENDING_FORGET_TOKEN, state.pendingForgetToken)
            putOrRemove(this, KEY_PENDING_FORGET_PRINCIPAL, state.pendingForgetPrincipalId?.value)
            putOrRemove(this, KEY_PENDING_VERIFICATION_TOKEN, state.pendingVerificationToken)
            putOrRemove(this, KEY_PENDING_VERIFICATION_PRINCIPAL, state.pendingVerificationPrincipalId?.value)
            putOrRemove(this, KEY_PENDING_VERIFICATION_EXPIRES_AT, state.pendingVerificationExpiresAtIso)
            putOrRemove(this, KEY_PENDING_CHALLENGE_NONCE, state.pendingChallengeNonce)
            putOrRemove(this, KEY_PENDING_CHALLENGE_EXPIRES_AT, state.pendingChallengeExpiresAtIso)
            putOrRemove(this, KEY_LAST_REJECTED_NONCE, state.lastRejectedNonce)
            val retryAfter = state.retryAfterEpochSeconds
            if (retryAfter != null && retryAfter > 0L) {
                putLong(KEY_RETRY_AFTER_EPOCH_SECONDS, retryAfter)
            } else {
                remove(KEY_RETRY_AFTER_EPOCH_SECONDS)
            }
            putBoolean(KEY_PERMISSION_REQUESTED_ONCE, state.permissionRequestedOnce)
        }
    }

    private fun putOrRemove(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: String?,
    ) {
        if (value.isNullOrBlank()) {
            editor.remove(key)
        } else {
            editor.putString(key, value)
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        const val PREFS_NAME = "kinetix_fcm"
        const val KEY_FCM_TOKEN = "fcm_registration_token"
        const val KEY_REGISTERED_TOKEN = "fcm_registered_token"
        const val KEY_REGISTERED_PRINCIPAL = "fcm_registered_principal"
        const val KEY_PENDING_FORGET_TOKEN = "fcm_pending_forget_token"
        const val KEY_PENDING_FORGET_PRINCIPAL = "fcm_pending_forget_principal"
        const val KEY_PENDING_VERIFICATION_TOKEN = "fcm_pending_verification_token"
        const val KEY_PENDING_VERIFICATION_PRINCIPAL = "fcm_pending_verification_principal"
        const val KEY_PENDING_VERIFICATION_EXPIRES_AT = "fcm_pending_verification_expires_at"
        const val KEY_PENDING_CHALLENGE_NONCE = "fcm_pending_challenge_nonce"
        const val KEY_PENDING_CHALLENGE_EXPIRES_AT = "fcm_pending_challenge_expires_at"
        const val KEY_LAST_REJECTED_NONCE = "fcm_last_rejected_nonce"
        const val KEY_RETRY_AFTER_EPOCH_SECONDS = "fcm_retry_after_epoch_seconds"
        const val KEY_PERMISSION_REQUESTED_ONCE = "fcm_permission_requested_once"
    }
}
