package com.kinetix.shop.viewmodels.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.BuildConfig
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.auth.SessionSignedIn
import com.kinetix.shop.models.auth.SessionState
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notification.DeviceVerificationChallenge
import com.kinetix.shop.models.notification.PushDeviceRegistrationSnapshot
import com.kinetix.shop.models.transaction.PendingTransactionOperationType
import com.kinetix.shop.models.transaction.PendingTransactionState
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.repositories.notification.PushNotificationRepository
import com.kinetix.shop.services.config.FeatureFlagProvider
import com.kinetix.shop.services.local.PendingTransactionStore
import com.kinetix.shop.services.notification.PushMessageHandler
import com.kinetix.shop.services.outbox.OutboxSyncScheduler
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
    private val outboxSyncScheduler: OutboxSyncScheduler,
    private val pushMessageHandler: PushMessageHandler,
    private val pushNotificationRepository: PushNotificationRepository,
) : ViewModel() {
    constructor(
        sessionRepository: SessionRepository,
        featureFlagProvider: FeatureFlagProvider,
        pendingTransactionStore: PendingTransactionStore,
        outboxSyncScheduler: OutboxSyncScheduler,
        pushMessageHandler: PushMessageHandler,
    ) : this(
        sessionRepository = sessionRepository,
        featureFlagProvider = featureFlagProvider,
        pendingTransactionStore = pendingTransactionStore,
        outboxSyncScheduler = outboxSyncScheduler,
        pushMessageHandler = pushMessageHandler,
        pushNotificationRepository = object : PushNotificationRepository {
            override val registrationSnapshot: StateFlow<PushDeviceRegistrationSnapshot> =
                MutableStateFlow(PushDeviceRegistrationSnapshot())
            override suspend fun refreshLocalSnapshot(): PushDeviceRegistrationSnapshot {
                return PushDeviceRegistrationSnapshot()
            }
            override suspend fun registerDeviceIfNeeded(
                force: Boolean,
            ): com.kinetix.shop.core.result.Result<PushDeviceRegistrationSnapshot> {
                return Ok(PushDeviceRegistrationSnapshot())
            }
            override suspend fun hasRequestedPermission(): Boolean {
                return false
            }
            override suspend fun markPermissionRequested() {}
        },
    )
    constructor(
        sessionRepository: SessionRepository,
        featureFlagProvider: FeatureFlagProvider,
        pendingTransactionStore: PendingTransactionStore,
        outboxSyncScheduler: OutboxSyncScheduler,
    ) : this(
        sessionRepository = sessionRepository,
        featureFlagProvider = featureFlagProvider,
        pendingTransactionStore = pendingTransactionStore,
        outboxSyncScheduler = outboxSyncScheduler,
        pushMessageHandler = object : PushMessageHandler {
            override val latestVerificationChallenge: StateFlow<DeviceVerificationChallenge?> =
                MutableStateFlow(null)
            override val pendingDeepLinkOrderId: StateFlow<OrderId?> =
                MutableStateFlow(null)
            override fun onNewDeviceToken(token: String) {}
            override fun onDataMessageReceived(data: Map<String, String>) {}
            override fun clearVerificationChallenge() {}
            override fun onNotificationOrderDeepLink(rawOrderId: String?) {}
            override fun consumePendingDeepLinkOrderId() {}
        },
    )

    constructor(
        sessionRepository: SessionRepository,
        featureFlagProvider: FeatureFlagProvider,
        pendingTransactionStore: PendingTransactionStore,
    ) : this(
        sessionRepository = sessionRepository,
        featureFlagProvider = featureFlagProvider,
        pendingTransactionStore = pendingTransactionStore,
        outboxSyncScheduler = object : OutboxSyncScheduler {
            override fun scheduleSync() {}
        },
    )
    val sessionState: StateFlow<SessionState> = sessionRepository.sessionState
    val pendingDeepLinkOrderId: StateFlow<OrderId?> = pushMessageHandler.pendingDeepLinkOrderId

    private val mutableForceUpdateRequired = MutableStateFlow(
        featureFlagProvider.isForceUpdateRequired(BuildConfig.VERSION_CODE)
    )
    val forceUpdateRequired: StateFlow<Boolean> = mutableForceUpdateRequired.asStateFlow()

    private val mutableUnfinishedTopUpCount = MutableStateFlow(0)
    val unfinishedTopUpCount: StateFlow<Int> = mutableUnfinishedTopUpCount.asStateFlow()

    private val mutableUnfinishedCheckoutCount = MutableStateFlow(0)
    val unfinishedCheckoutCount: StateFlow<Int> = mutableUnfinishedCheckoutCount.asStateFlow()

    private var refreshJob: Job? = null
    private var pendingCheckJob: Job? = null

    init {
        viewModelScope.launch {
            sessionRepository.restoreSession()
        }
        viewModelScope.launch {
            sessionRepository.sessionState.collect { state ->
                syncUnfinishedTransactions(state)
                if (state is SessionSignedIn) {
                    if (featureFlagProvider.isOutboxSyncEnabled()) {
                        outboxSyncScheduler.scheduleSync()
                    }
                    pushNotificationRepository.registerDeviceIfNeeded(force = false)
                }
            }
        }
        refreshFlags()
    }

    fun onAppForegrounded() {
        refreshFlags()
        refreshPendingTransactions()
        if (sessionRepository.sessionState.value is SessionSignedIn) {
            if (featureFlagProvider.isOutboxSyncEnabled()) {
                outboxSyncScheduler.scheduleSync()
            }
            viewModelScope.launch {
                pushNotificationRepository.registerDeviceIfNeeded(force = false)
            }
        }
    }

    fun refreshPendingTransactions() {
        pendingCheckJob?.cancel()
        pendingCheckJob = viewModelScope.launch {
            syncUnfinishedTransactions(sessionRepository.sessionState.value)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            sessionRepository.signOut()
        }
    }

    fun consumePendingDeepLinkOrderId() {
        pushMessageHandler.consumePendingDeepLinkOrderId()
    }

    private suspend fun syncUnfinishedTransactions(
        state: SessionState,
    ) {
        val signedIn = state as? SessionSignedIn
        if (signedIn == null) {
            mutableUnfinishedTopUpCount.value = 0
            mutableUnfinishedCheckoutCount.value = 0
            return
        }

        val topUpCount = if (signedIn.session.isBuyerAccount) {
            countUnfinishedByOperation(
                principalId = signedIn.session.principalId,
                operationType = PendingTransactionOperationType.TOP_UP,
            )
        } else {
            0
        }
        val checkoutCount = countUnfinishedByOperation(
            principalId = signedIn.session.principalId,
            operationType = PendingTransactionOperationType.CHECKOUT,
        )
        mutableUnfinishedTopUpCount.value = topUpCount
        mutableUnfinishedCheckoutCount.value = checkoutCount
    }

    private suspend fun countUnfinishedByOperation(
        principalId: PrincipalId,
        operationType: PendingTransactionOperationType,
    ): Int {
        return when (
            val listResult = pendingTransactionStore.listByPrincipal(
                principalId = principalId,
                operationType = operationType,
                includeConcluded = false,
            )
        ) {
            is Ok -> listResult.value.count { record ->
                record.state == PendingTransactionState.SUBMITTING ||
                    record.state == PendingTransactionState.UNKNOWN_OUTCOME
            }

            is Err -> 0
        }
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
