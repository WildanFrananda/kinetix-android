package com.kinetix.shop.services.notification

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.time.Clock
import com.kinetix.shop.dto.notification.RegisterDeviceRequestDto
import com.kinetix.shop.dto.notification.VerifyDeviceRequestDto
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.models.notification.PushRegistrationStatus
import com.kinetix.shop.models.notification.PushTokenState
import com.kinetix.shop.models.outbox.OutboxFlushOutcome
import com.kinetix.shop.services.remote.NotificationApiService
import com.kinetix.shop.services.session.SessionExecutionGateway
import com.kinetix.shop.services.telemetry.CrashReporter
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class DefaultPushDeviceCoordinator @Inject constructor(
    private val apiService: NotificationApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionExecutionGateway: SessionExecutionGateway,
    private val fcmTokenStore: FcmTokenStore,
    private val fcmTokenProvider: FcmTokenProvider,
    private val pushDeviceForgetter: PushDeviceForgetter,
    private val verificationScheduler: DeviceVerificationScheduler,
    private val errorClassifier: NotificationErrorClassifier,
    private val clock: Clock,
    private val crashReporter: CrashReporter,
) : PushDeviceCoordinator {
    private val stateMutex = Mutex()
    private val inRunRegisteredPairs = mutableSetOf<Pair<String, PrincipalId>>()

    private val mutableSnapshot = MutableStateFlow(
        PushDeviceRegistrationSnapshot(
            isPushConfigured = fcmTokenProvider.isPushConfigured(),
            status = if (fcmTokenProvider.isPushConfigured()) {
                PushRegistrationStatus.UNREGISTERED
            } else {
                PushRegistrationStatus.NOT_CONFIGURED
            },
        )
    )
    override val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot> =
        mutableSnapshot.asStateFlow()

    override suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot {
        return stateMutex.withLock {
            val state = fcmTokenStore.readState()
            val principalId = sessionExecutionGateway.currentSession.value?.principalId
            val snapshot = buildSnapshot(
                state = state,
                activePrincipalId = principalId,
                overrideStatus = null,
            )
            mutableSnapshot.value = snapshot
            snapshot
        }
    }

    override suspend fun registerDeviceIfNeeded(
        force: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        return stateMutex.withLock {
            registerDeviceLocked(
                force = force,
                allowAddressGoneRefresh = true,
            )
        }
    }

    override suspend fun onTokenRotated(
        newToken: String,
    ): Result<PushDeviceRegistrationSnapshot> {
        val trimmed = newToken.trim()
        if (trimmed.isEmpty() || trimmed.length > NetworkPolicy.NOTIFICATION_MAX_DEVICE_TOKEN_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.NOTIFICATION_DEVICE_TOKEN_INVALID))
        }
        return stateMutex.withLock {
            val currentState = fcmTokenStore.readState()
            val rotatedState = promotePreviousTokenIfChanged(
                state = currentState,
                freshToken = trimmed,
            )
            fcmTokenStore.writeState(rotatedState)
            registerDeviceLocked(
                force = true,
                allowAddressGoneRefresh = true,
            )
        }
    }

    override suspend fun handleVerificationChallenge(
        nonce: String,
        expiresAtIso: String,
    ): Result<PushDeviceRegistrationSnapshot> {
        val trimmedNonce = nonce.trim()
        val trimmedExpiresAt = expiresAtIso.trim()
        if (trimmedNonce.isEmpty() || trimmedNonce.length > NetworkPolicy.NOTIFICATION_MAX_NONCE_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.NOTIFICATION_NONCE_INVALID))
        }

        return stateMutex.withLock {
            var state = fcmTokenStore.readState()
            if (trimmedNonce == state.lastRejectedNonce) {
                val snapshot = buildSnapshot(
                    state = state,
                    activePrincipalId = sessionExecutionGateway.currentSession.value?.principalId,
                    overrideStatus = null,
                )
                mutableSnapshot.value = snapshot
                return@withLock Ok(snapshot)
            }

            if (isExpiredIso(trimmedExpiresAt)) {
                state = state.copy(
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtIso = null,
                )
                fcmTokenStore.writeState(state)
                val snapshot = buildSnapshot(
                    state = state,
                    activePrincipalId = sessionExecutionGateway.currentSession.value?.principalId,
                    overrideStatus = null,
                )
                mutableSnapshot.value = snapshot
                return@withLock Ok(snapshot)
            }

            state = state.copy(
                pendingChallengeNonce = trimmedNonce,
                pendingChallengeExpiresAtIso = trimmedExpiresAt,
            )
            fcmTokenStore.writeState(state)
            redeemChallengeLocked(
                nonce = trimmedNonce,
                expiresAtIso = trimmedExpiresAt,
                scheduleOnTransient = true,
            )
        }
    }

    override suspend fun flushPendingVerificationChallenge(): OutboxFlushOutcome {
        return stateMutex.withLock {
            val state = fcmTokenStore.readState()
            val nonce = state.pendingChallengeNonce?.takeIf { it.isNotBlank() }
                ?: return@withLock OutboxFlushOutcome.COMPLETED
            val expiresAtIso = state.pendingChallengeExpiresAtIso?.takeIf { it.isNotBlank() }
                ?: return@withLock OutboxFlushOutcome.COMPLETED

            if (isExpiredIso(expiresAtIso) || nonce == state.lastRejectedNonce) {
                fcmTokenStore.writeState(
                    state.copy(
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtIso = null,
                    )
                )
                return@withLock OutboxFlushOutcome.COMPLETED
            }

            val result = redeemChallengeLocked(
                nonce = nonce,
                expiresAtIso = expiresAtIso,
                scheduleOnTransient = false,
            )
            when (result) {
                is Ok -> OutboxFlushOutcome.COMPLETED
                is Err -> {
                    if (isRetryableChallengeFailure(result.failure) && !isExpiredIso(expiresAtIso)) {
                        OutboxFlushOutcome.RETRY_LATER
                    } else {
                        OutboxFlushOutcome.COMPLETED
                    }
                }
            }
        }
    }

    override suspend fun hasRequestedPermission(): Boolean {
        return fcmTokenStore.readState().permissionRequestedOnce
    }

    override suspend fun markPermissionRequested() {
        stateMutex.withLock {
            val state = fcmTokenStore.readState()
            if (!state.permissionRequestedOnce) {
                fcmTokenStore.writeState(state.copy(permissionRequestedOnce = true))
            }
        }
    }

    private suspend fun registerDeviceLocked(
        force: Boolean,
        allowAddressGoneRefresh: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        val session = resolveActiveSession()
            ?: run {
                val state = fcmTokenStore.readState()
                val snapshot = buildSnapshot(
                    state = state,
                    activePrincipalId = null,
                    overrideStatus = null,
                )
                mutableSnapshot.value = snapshot
                return Err(UnauthorizedFailure(code = "NOT_SIGNED_IN"))
            }

        var state = fcmTokenStore.readState()
        val fetchedToken = fcmTokenProvider.fetchCurrentToken()
        val activeToken = fetchedToken ?: state.currentToken

        if (activeToken.isNullOrBlank()) {
            val status = if (fcmTokenProvider.isPushConfigured()) {
                PushRegistrationStatus.UNREGISTERED
            } else {
                PushRegistrationStatus.NOT_CONFIGURED
            }
            val snapshot = buildSnapshot(
                state = state,
                activePrincipalId = session.principalId,
                overrideStatus = status,
            )
            mutableSnapshot.value = snapshot
            return Ok(snapshot)
        }

        if (activeToken.length > NetworkPolicy.NOTIFICATION_MAX_DEVICE_TOKEN_LENGTH) {
            return Err(ClientValidationFailure(ClientValidationReason.NOTIFICATION_DEVICE_TOKEN_INVALID))
        }

        val rotatedState = promotePreviousTokenIfChanged(
            state = state,
            freshToken = activeToken,
        )
        if (rotatedState != state) {
            state = rotatedState
            fcmTokenStore.writeState(state)
        }

        val pendingForgetToken = state.pendingForgetToken
        if (pendingForgetToken != null &&
            pendingForgetToken != activeToken &&
            state.pendingForgetPrincipalId == session.principalId
        ) {
            val forgetOutcome = pushDeviceForgetter.forgetStaleToken(session, pendingForgetToken)
            if (forgetOutcome is Ok) {
                state = fcmTokenStore.readState()
            }
        }

        val now = clock.nowEpochSeconds()
        val pair = activeToken to session.principalId
        if (!force &&
            pair in inRunRegisteredPairs &&
            state.registeredToken == activeToken &&
            state.registeredPrincipalId == session.principalId
        ) {
            val snapshot = buildSnapshot(
                state = state,
                activePrincipalId = session.principalId,
                overrideStatus = PushRegistrationStatus.REGISTERED,
            )
            mutableSnapshot.value = snapshot
            return Ok(snapshot)
        }

        val retryAfter = state.retryAfterEpochSeconds
        if (!force && retryAfter != null && now < retryAfter) {
            val status = if (state.pendingVerificationToken == activeToken &&
                state.pendingVerificationPrincipalId == session.principalId
            ) {
                PushRegistrationStatus.VERIFICATION_PENDING
            } else {
                PushRegistrationStatus.RATE_LIMITED
            }
            val snapshot = buildSnapshot(
                state = state,
                activePrincipalId = session.principalId,
                overrideStatus = status,
            )
            mutableSnapshot.value = snapshot
            return Ok(snapshot)
        }

        val registerResult = sessionExecutionGateway.withValidSession { validSession ->
            safeApiCaller.execute(
                call = {
                    apiService.registerDevice(
                        bearerToken = "Bearer ${validSession.accessToken}",
                        request = RegisterDeviceRequestDto(
                            deviceToken = activeToken,
                            platform = PLATFORM_ANDROID,
                        ),
                    )
                },
                onErrorOverride = errorClassifier::classify,
                transform = { dto -> Ok(dto) },
            )
        }

        return when (registerResult) {
            is Ok -> {
                val dto = registerResult.value
                if (dto.registered) {
                    val updated = state.copy(
                        currentToken = activeToken,
                        registeredToken = activeToken,
                        registeredPrincipalId = session.principalId,
                        pendingVerificationToken = null,
                        pendingVerificationPrincipalId = null,
                        pendingVerificationExpiresAtIso = null,
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtIso = null,
                        retryAfterEpochSeconds = null,
                    )
                    fcmTokenStore.writeState(updated)
                    inRunRegisteredPairs.add(pair)
                    val snapshot = buildSnapshot(
                        state = updated,
                        activePrincipalId = session.principalId,
                        overrideStatus = PushRegistrationStatus.REGISTERED,
                    )
                    mutableSnapshot.value = snapshot
                    Ok(snapshot)
                } else {
                    val pendingState = state.copy(
                        currentToken = activeToken,
                        pendingVerificationToken = activeToken,
                        pendingVerificationPrincipalId = session.principalId,
                        pendingVerificationExpiresAtIso = dto.expiresAt,
                        retryAfterEpochSeconds = null,
                    )
                    fcmTokenStore.writeState(pendingState)
                    val bufferedNonce = pendingState.pendingChallengeNonce
                    val bufferedExpiresAt = pendingState.pendingChallengeExpiresAtIso
                    if (!bufferedNonce.isNullOrBlank() &&
                        !bufferedExpiresAt.isNullOrBlank() &&
                        bufferedNonce != pendingState.lastRejectedNonce &&
                        !isExpiredIso(bufferedExpiresAt)
                    ) {
                        redeemChallengeLocked(
                            nonce = bufferedNonce,
                            expiresAtIso = bufferedExpiresAt,
                            scheduleOnTransient = true,
                        )
                    } else {
                        val snapshot = buildSnapshot(
                            state = pendingState,
                            activePrincipalId = session.principalId,
                            overrideStatus = PushRegistrationStatus.VERIFICATION_PENDING,
                        )
                        mutableSnapshot.value = snapshot
                        Ok(snapshot)
                    }
                }
            }

            is Err -> {
                handleRegisterFailureLocked(
                    failure = registerResult.failure,
                    state = state,
                    activeToken = activeToken,
                    principalId = session.principalId,
                    allowAddressGoneRefresh = allowAddressGoneRefresh,
                )
            }
        }
    }

    private suspend fun handleRegisterFailureLocked(
        failure: Failure,
        state: PushTokenState,
        activeToken: String,
        principalId: PrincipalId,
        allowAddressGoneRefresh: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        val now = clock.nowEpochSeconds()

        if (failure is ValidationFailure && failure.code == "ADDRESS_GONE" && allowAddressGoneRefresh) {
            val freshToken = fcmTokenProvider.refreshTokenAfterGone()
            if (!freshToken.isNullOrBlank() && freshToken != activeToken) {
                val updated = state.copy(
                    currentToken = freshToken,
                    registeredToken = if (state.registeredToken == activeToken) null else state.registeredToken,
                    registeredPrincipalId = if (state.registeredToken == activeToken) null else state.registeredPrincipalId,
                    pendingVerificationToken = null,
                    pendingVerificationPrincipalId = null,
                    pendingVerificationExpiresAtIso = null,
                    retryAfterEpochSeconds = null,
                )
                fcmTokenStore.writeState(updated)
                return registerDeviceLocked(
                    force = true,
                    allowAddressGoneRefresh = false,
                )
            }
        }

        if (failure is RateLimitedFailure) {
            val waitSeconds = (failure.retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS)
                .coerceAtLeast(1)
            val retryAt = now + waitSeconds
            val updated = if (failure.code == "VERIFICATION_ALREADY_PENDING") {
                state.copy(
                    pendingVerificationToken = activeToken,
                    pendingVerificationPrincipalId = principalId,
                    retryAfterEpochSeconds = retryAt,
                )
            } else {
                state.copy(
                    retryAfterEpochSeconds = retryAt,
                )
            }
            fcmTokenStore.writeState(updated)

            if (failure.code == "VERIFICATION_ALREADY_PENDING") {
                val bufferedNonce = updated.pendingChallengeNonce
                val bufferedExpiresAt = updated.pendingChallengeExpiresAtIso
                if (!bufferedNonce.isNullOrBlank() &&
                    !bufferedExpiresAt.isNullOrBlank() &&
                    bufferedNonce != updated.lastRejectedNonce &&
                    !isExpiredIso(bufferedExpiresAt)
                ) {
                    return redeemChallengeLocked(
                        nonce = bufferedNonce,
                        expiresAtIso = bufferedExpiresAt,
                        scheduleOnTransient = true,
                    )
                }
            }

            val status = if (failure.code == "VERIFICATION_ALREADY_PENDING") {
                PushRegistrationStatus.VERIFICATION_PENDING
            } else {
                PushRegistrationStatus.RATE_LIMITED
            }
            mutableSnapshot.value = buildSnapshot(
                state = updated,
                activePrincipalId = principalId,
                overrideStatus = status,
            )
            return Err(failure)
        }

        if (failure is ConflictFailure && failure.code == "SENDER_REJECTED") {
            crashReporter.recordBreadcrumb(
                category = "fcm",
                message = "device_registration_sender_rejected",
            )
            mutableSnapshot.value = buildSnapshot(
                state = state,
                activePrincipalId = principalId,
                overrideStatus = PushRegistrationStatus.REJECTED,
            )
            return Err(failure)
        }

        if (failure is UnavailableFailure) {
            val updated = if (failure.retryAfterSeconds != null && failure.retryAfterSeconds > 0) {
                state.copy(retryAfterEpochSeconds = now + failure.retryAfterSeconds)
            } else {
                state
            }
            if (updated != state) {
                fcmTokenStore.writeState(updated)
            }
            mutableSnapshot.value = buildSnapshot(
                state = updated,
                activePrincipalId = principalId,
                overrideStatus = PushRegistrationStatus.UNAVAILABLE,
            )
            return Err(failure)
        }

        mutableSnapshot.value = buildSnapshot(
            state = state,
            activePrincipalId = principalId,
            overrideStatus = PushRegistrationStatus.UNAVAILABLE,
        )
        return Err(failure)
    }

    private suspend fun redeemChallengeLocked(
        nonce: String,
        expiresAtIso: String,
        scheduleOnTransient: Boolean,
    ): Result<PushDeviceRegistrationSnapshot> {
        val session = resolveActiveSession()
            ?: return Err(UnauthorizedFailure(code = "NOT_SIGNED_IN"))

        val state = fcmTokenStore.readState()
        val expectedPrincipal = state.pendingVerificationPrincipalId
        if (expectedPrincipal != null && expectedPrincipal != session.principalId) {
            return Err(UnauthorizedFailure(code = "PRINCIPAL_MISMATCH"))
        }

        val token = state.pendingVerificationToken
            ?: state.currentToken
            ?: fcmTokenProvider.fetchCurrentToken()
            ?: return Err(ClientValidationFailure(ClientValidationReason.NOTIFICATION_DEVICE_TOKEN_INVALID))

        if (isExpiredIso(expiresAtIso)) {
            val cleared = state.copy(
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtIso = null,
            )
            fcmTokenStore.writeState(cleared)
            val snapshot = buildSnapshot(
                state = cleared,
                activePrincipalId = session.principalId,
                overrideStatus = null,
            )
            mutableSnapshot.value = snapshot
            return Ok(snapshot)
        }

        val verifyResult = sessionExecutionGateway.withValidSession { validSession ->
            safeApiCaller.execute(
                call = {
                    apiService.verifyDevice(
                        bearerToken = "Bearer ${validSession.accessToken}",
                        request = VerifyDeviceRequestDto(
                            deviceToken = token,
                            nonce = nonce,
                        ),
                    )
                },
                onErrorOverride = errorClassifier::classify,
                transform = { dto -> Ok(dto) },
            )
        }

        return when (verifyResult) {
            is Ok -> {
                val verifiedState = state.copy(
                    currentToken = token,
                    registeredToken = token,
                    registeredPrincipalId = session.principalId,
                    pendingVerificationToken = null,
                    pendingVerificationPrincipalId = null,
                    pendingVerificationExpiresAtIso = null,
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtIso = null,
                    retryAfterEpochSeconds = null,
                )
                fcmTokenStore.writeState(verifiedState)
                inRunRegisteredPairs.add(token to session.principalId)
                val snapshot = buildSnapshot(
                    state = verifiedState,
                    activePrincipalId = session.principalId,
                    overrideStatus = PushRegistrationStatus.REGISTERED,
                )
                mutableSnapshot.value = snapshot
                Ok(snapshot)
            }

            is Err -> {
                val failure = verifyResult.failure
                if (failure is ValidationFailure && failure.code == "VERIFICATION_FAILED") {
                    val updated = state.copy(
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtIso = null,
                        lastRejectedNonce = nonce,
                    )
                    fcmTokenStore.writeState(updated)
                    mutableSnapshot.value = buildSnapshot(
                        state = updated,
                        activePrincipalId = session.principalId,
                        overrideStatus = PushRegistrationStatus.VERIFICATION_PENDING,
                    )
                    return Err(failure)
                }

                if (failure is ValidationFailure && failure.code == "VERIFICATION_NOT_PENDING") {
                    val cleared = state.copy(
                        pendingVerificationToken = null,
                        pendingVerificationPrincipalId = null,
                        pendingVerificationExpiresAtIso = null,
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtIso = null,
                        retryAfterEpochSeconds = null,
                    )
                    fcmTokenStore.writeState(cleared)
                    return registerDeviceLocked(
                        force = true,
                        allowAddressGoneRefresh = true,
                    )
                }

                if (scheduleOnTransient && isRetryableChallengeFailure(failure) && !isExpiredIso(expiresAtIso)) {
                    verificationScheduler.scheduleVerification()
                }
                Err(failure)
            }
        }
    }

    private suspend fun resolveActiveSession(): StoredSession? {
        val current = sessionExecutionGateway.currentSession.value
        if (current != null) {
            return current
        }
        return when (val restored = sessionExecutionGateway.restoreSession()) {
            is Ok -> restored.value
            is Err -> null
        }
    }

    private fun promotePreviousTokenIfChanged(
        state: PushTokenState,
        freshToken: String,
    ): PushTokenState {
        val previousRegistered = state.registeredToken
        val previousPrincipal = state.registeredPrincipalId
        return if (previousRegistered != null &&
            previousRegistered != freshToken &&
            previousPrincipal != null
        ) {
            state.copy(
                currentToken = freshToken,
                pendingForgetToken = previousRegistered,
                pendingForgetPrincipalId = previousPrincipal,
            )
        } else {
            state.copy(currentToken = freshToken)
        }
    }

    private fun buildSnapshot(
        state: PushTokenState,
        activePrincipalId: PrincipalId?,
        overrideStatus: PushRegistrationStatus?,
    ): PushDeviceRegistrationSnapshot {
        val configured = fcmTokenProvider.isPushConfigured() || !state.currentToken.isNullOrBlank()
        val now = clock.nowEpochSeconds()
        val derivedStatus = overrideStatus ?: when {
            !configured -> PushRegistrationStatus.NOT_CONFIGURED
            activePrincipalId != null &&
                state.registeredToken != null &&
                state.registeredToken == state.currentToken &&
                state.registeredPrincipalId == activePrincipalId -> PushRegistrationStatus.REGISTERED
            activePrincipalId != null &&
                state.pendingVerificationToken != null &&
                state.pendingVerificationPrincipalId == activePrincipalId &&
                (state.pendingVerificationExpiresAtIso == null || !isExpiredIso(state.pendingVerificationExpiresAtIso)) ->
                PushRegistrationStatus.VERIFICATION_PENDING
            state.retryAfterEpochSeconds != null && now < state.retryAfterEpochSeconds ->
                PushRegistrationStatus.RATE_LIMITED
            else -> PushRegistrationStatus.UNREGISTERED
        }

        return PushDeviceRegistrationSnapshot(
            isPushConfigured = configured,
            status = derivedStatus,
            currentToken = state.currentToken,
            registeredPrincipalId = state.registeredPrincipalId,
            verificationExpiresAtIso = state.pendingVerificationExpiresAtIso,
            retryAfterEpochSeconds = state.retryAfterEpochSeconds?.takeIf { it > now },
        )
    }

    private fun isExpiredIso(
        isoTimestamp: String,
    ): Boolean {
        return try {
            Instant.parse(isoTimestamp.trim()).epochSecond <= clock.nowEpochSeconds()
        } catch (_: DateTimeParseException) {
            true
        }
    }

    private fun isRetryableChallengeFailure(
        failure: Failure,
    ): Boolean {
        return when (failure) {
            is NetworkFailure,
            is TimeoutFailure,
            is UnavailableFailure,
            is UnknownOutcomeFailure,
            is RateLimitedFailure -> true

            else -> false
        }
    }

    companion object {
        const val PLATFORM_ANDROID = "ANDROID"
    }
}
