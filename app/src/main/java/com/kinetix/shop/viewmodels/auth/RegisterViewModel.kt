package com.kinetix.shop.viewmodels.auth

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.config.TurnstileConfig
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.SignInDelayedFailure
import com.kinetix.shop.core.network.BotChallengeHelper
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.time.DelayCountdownTimer
import com.kinetix.shop.repositories.auth.AuthRepository
import com.kinetix.shop.state.common.AsyncFormUiState
import com.kinetix.shop.state.common.FormAuthenticatedUiState
import com.kinetix.shop.state.common.FormBotChallengeRequiredUiState
import com.kinetix.shop.state.common.FormDelayedUiState
import com.kinetix.shop.state.common.FormErrorUiState
import com.kinetix.shop.state.common.FormIdleUiState
import com.kinetix.shop.state.common.FormSubmittingUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val turnstileConfig: TurnstileConfig,
) : ViewModel() {
    constructor(
        authRepository: AuthRepository,
    ) : this(
        authRepository = authRepository,
        turnstileConfig = TurnstileConfig(),
    )

    private val countdownTimer = DelayCountdownTimer(viewModelScope)
    private val mutableState = MutableStateFlow<AsyncFormUiState>(FormIdleUiState)
    val uiState: StateFlow<AsyncFormUiState> = mutableState.asStateFlow()

    fun register(
        email: String,
        password: String,
        turnstileToken: String? = null,
    ) {
        val current = mutableState.value
        if (current is FormSubmittingUiState || current is FormDelayedUiState) {
            return
        }
        if (email.isBlank() || password.isBlank()) {
            mutableState.value = FormErrorUiState(
                ClientValidationFailure(ClientValidationReason.CREDENTIALS_REQUIRED)
            )
            return
        }
        if (password.length < NetworkPolicy.MIN_PASSWORD_LENGTH) {
            mutableState.value = FormErrorUiState(
                ClientValidationFailure(ClientValidationReason.PASSWORD_TOO_SHORT)
            )
            return
        }

        mutableState.value = FormSubmittingUiState
        viewModelScope.launch {
            when (val result = authRepository.register(email.trim(), password, turnstileToken)) {
                is Ok -> {
                    mutableState.value = FormAuthenticatedUiState
                }
                is Err -> {
                    val failure = result.failure
                    if (failure is SignInDelayedFailure) {
                        countdownTimer.start(
                            seconds = failure.retryAfterSeconds,
                            onTick = { remaining ->
                                mutableState.value = FormDelayedUiState(remaining)
                            },
                            onFinished = {
                                mutableState.value = FormIdleUiState
                            },
                        )
                    } else if (BotChallengeHelper.isBotChallengeFailure(failure) && turnstileToken == null) {
                        val challengeUrl = BotChallengeHelper.resolveChallengeUrl(
                            baseUrl = turnstileConfig.baseUrl,
                            challengePath = (failure as? ForbiddenFailure)?.challengeUrl,
                        )
                        if (challengeUrl != null) {
                            mutableState.value = FormBotChallengeRequiredUiState(
                                challengeUrl = challengeUrl,
                            )
                        } else {
                            mutableState.value = FormErrorUiState(failure)
                        }
                    } else {
                        mutableState.value = FormErrorUiState(failure)
                    }
                }
            }
        }
    }

    fun cancelBotChallenge() {
        if (mutableState.value is FormBotChallengeRequiredUiState) {
            mutableState.value = FormIdleUiState
        }
    }

    fun failBotChallenge() {
        if (mutableState.value is FormBotChallengeRequiredUiState) {
            mutableState.value = FormErrorUiState(ForbiddenFailure(code = "BOT_CHALLENGE_FAILED"))
        }
    }

    fun consumeNavigationEvent() {
        if (mutableState.value is FormAuthenticatedUiState) {
            mutableState.value = FormIdleUiState
        }
    }

    @SuppressLint("EmptySuperCall")
    override fun onCleared() {
        countdownTimer.cancel()
    }
}
