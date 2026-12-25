package com.kinetix.shop.viewmodels.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.BuildConfig
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionState
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.services.local.PendingTransactionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val featureFlagProvider: FeatureFlagProvider,
    private val pendingTransactionStore: PendingTransactionStore,
) : ViewModel() {
    val sessionState: StateFlow<SessionState> = sessionRepository.sessionState

    private val mutableForceUpdateRequired = MutableStateFlow(
        featureFlagProvider.isForceUpdateRequired(BuildConfig.VERSION_CODE)
    )
    val forceUpdateRequired: StateFlow<Boolean> = mutableForceUpdateRequired.asStateFlow()

    private val mutableUnfinishedTopUpCount = MutableStateFlow(0)
    val unfinishedTopUpCount: StateFlow<Int> = mutableUnfinishedTopUpCount.asStateFlow()

    private var refreshJob: Job? = null
    private var pendingCheckJob: Job? = null

    init {
        viewModelScope.launch {
            sessionRepository.restoreSession()
        }
        viewModelScope.launch {
            sessionRepository.sessionState.collect { state ->
                syncUnfinishedTopUps(state)
            }
        }
        refreshFlags()
    }

    fun onAppForegrounded() {
        refreshFlags()
        refreshPendingTransactions()
    }

    fun refreshPendingTransactions() {
        pendingCheckJob?.cancel()
        pendingCheckJob = viewModelScope.launch {
            syncUnfinishedTopUps(sessionRepository.sessionState.value)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            sessionRepository.signOut()
        }
    }

    private suspend fun syncUnfinishedTopUps(
        state: SessionState,
    ) {
        val signedIn = state as? SessionSignedIn
        if (signedIn == null || !signedIn.session.isBuyerAccount) {
            mutableUnfinishedTopUpCount.value = 0
            return
        }

        val count = when (
            val listResult = pendingTransactionStore.listByPrincipal(
                principalId = signedIn.session.principalId,
                operationType = PendingTransactionOperationType.TOP_UP,
                includeConcluded = false,
            )
        ) {
            is Ok -> listResult.value.count { record ->
                record.state == PendingTransactionState.SUBMITTING ||
                    record.state == PendingTransactionState.UNKNOWN_OUTCOME
            }

            is Err -> 0
        }
        mutableUnfinishedTopUpCount.value = count
    }

    private fun refreshFlags() {
        if (refreshJob?.isActive == true) {
            return
        }
        refreshJob = viewModelScope.launch {
            featureFlagProvider.refreshFlags()
            mutableForceUpdateRequired.value = featureFlagProvider.isForceUpdateRequired(
                BuildConfig.VERSION_CODE,
            )
        }
    }
}
