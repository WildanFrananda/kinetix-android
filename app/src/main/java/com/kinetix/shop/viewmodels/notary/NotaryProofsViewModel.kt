package com.kinetix.shop.viewmodels.notary

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.repositories.notary.NotaryRepository
import com.kinetix.shop.repositories.review.ReviewRepository
import com.kinetix.shop.services.notary.ProofDocumentExporter
import com.kinetix.shop.state.notary.NotaryExportNotice
import com.kinetix.shop.state.notary.NotaryExportNoticeKind
import com.kinetix.shop.state.notary.NotaryPendingExport
import com.kinetix.shop.state.notary.NotaryProofTab
import com.kinetix.shop.state.notary.NotaryProofsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class NotaryProofsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val notaryRepository: NotaryRepository,
    private val reviewRepository: ReviewRepository,
    private val proofDocumentExporter: ProofDocumentExporter,
) : ViewModel() {
    private val initialTab: NotaryProofTab = parseTab(savedStateHandle.get<String>("initialTab"))
    private val initialOrderNumber: String = savedStateHandle.get<String>("orderNumber").orEmpty().trim()
    private val initialReviewId: String = savedStateHandle.get<String>("reviewId").orEmpty().trim()

    private val _uiState = MutableStateFlow(
        NotaryProofsUiState(
            selectedTab = initialTab,
            orderNumberInput = initialOrderNumber,
            reviewIdInput = initialReviewId,
        )
    )
    val uiState: StateFlow<NotaryProofsUiState> = _uiState.asStateFlow()

    private var liabilityJob: Job? = null
    private var orderEvidenceJob: Job? = null
    private var reviewEvidenceJob: Job? = null
    private var exportJob: Job? = null

    init {
        loadSavedConfirmedReviews()
        when (initialTab) {
            NotaryProofTab.BALANCE -> fetchLiabilityProofs()
            NotaryProofTab.ORDERS -> {
                if (initialOrderNumber.isNotEmpty()) {
                    fetchOrderEvidence()
                }
            }
            NotaryProofTab.REVIEWS -> {
                if (initialReviewId.isNotEmpty()) {
                    fetchReviewEvidence()
                }
            }
        }
    }

    fun selectTab(
        tab: NotaryProofTab,
    ) {
        _uiState.update { current ->
            current.copy(
                selectedTab = tab,
                exportNotice = null,
            )
        }
        val snapshot = _uiState.value
        when (tab) {
            NotaryProofTab.BALANCE -> {
                if (snapshot.liabilityBundle == null &&
                    snapshot.liabilityFailure == null &&
                    !snapshot.isLoadingLiability
                ) {
                    fetchLiabilityProofs()
                }
            }
            NotaryProofTab.ORDERS -> Unit
            NotaryProofTab.REVIEWS -> loadSavedConfirmedReviews()
        }
    }

    fun onEpochInputChanged(
        value: String,
    ) {
        _uiState.update { current ->
            current.copy(
                epochInput = value,
                liabilityFailure = null,
            )
        }
    }

    fun selectLatestEpoch() {
        _uiState.update { current ->
            current.copy(
                epochInput = "latest",
                liabilityFailure = null,
            )
        }
        fetchLiabilityProofs()
    }

    fun fetchLiabilityProofs() {
        liabilityJob?.cancel()
        val epoch = _uiState.value.epochInput
        liabilityJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoadingLiability = true,
                    liabilityFailure = null,
                )
            }
            when (val result = notaryRepository.getLiabilityProofs(epoch)) {
                is Ok -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingLiability = false,
                            liabilityBundle = result.value,
                            liabilityFailure = null,
                        )
                    }
                }
                is Err -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingLiability = false,
                            liabilityFailure = result.failure,
                        )
                    }
                }
            }
        }
    }

    fun onOrderNumberInputChanged(
        value: String,
    ) {
        _uiState.update { current ->
            current.copy(
                orderNumberInput = value,
                orderEvidenceFailure = null,
            )
        }
    }

    fun fetchOrderEvidence() {
        orderEvidenceJob?.cancel()
        val orderNumber = _uiState.value.orderNumberInput
        orderEvidenceJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoadingOrderEvidence = true,
                    orderEvidenceFailure = null,
                )
            }
            when (val result = notaryRepository.getOrderEvidenceProofs(orderNumber)) {
                is Ok -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingOrderEvidence = false,
                            orderEvidenceBundle = result.value,
                            orderEvidenceFailure = null,
                        )
                    }
                }
                is Err -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingOrderEvidence = false,
                            orderEvidenceFailure = result.failure,
                        )
                    }
                }
            }
        }
    }

    fun onReviewIdInputChanged(
        value: String,
    ) {
        _uiState.update { current ->
            current.copy(
                reviewIdInput = value,
                reviewEvidenceFailure = null,
            )
        }
    }

    fun selectSavedReviewId(
        reviewId: String,
    ) {
        _uiState.update { current ->
            current.copy(
                reviewIdInput = reviewId,
                reviewEvidenceFailure = null,
            )
        }
        fetchReviewEvidence()
    }

    fun fetchReviewEvidence() {
        reviewEvidenceJob?.cancel()
        val reviewId = _uiState.value.reviewIdInput
        reviewEvidenceJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoadingReviewEvidence = true,
                    reviewEvidenceFailure = null,
                )
            }
            when (val result = notaryRepository.getReviewEvidenceProofs(reviewId)) {
                is Ok -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingReviewEvidence = false,
                            reviewEvidenceBundle = result.value,
                            reviewEvidenceFailure = null,
                        )
                    }
                }
                is Err -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingReviewEvidence = false,
                            reviewEvidenceFailure = result.failure,
                        )
                    }
                }
            }
        }
    }

    fun refreshActiveTab() {
        when (_uiState.value.selectedTab) {
            NotaryProofTab.BALANCE -> fetchLiabilityProofs()
            NotaryProofTab.ORDERS -> {
                if (_uiState.value.orderNumberInput.isNotBlank()) {
                    fetchOrderEvidence()
                }
            }
            NotaryProofTab.REVIEWS -> {
                loadSavedConfirmedReviews()
                if (_uiState.value.reviewIdInput.isNotBlank()) {
                    fetchReviewEvidence()
                }
            }
        }
    }

    fun prepareExport(
        suggestedFileName: String,
        rawBytes: RawProofBytes,
    ) {
        _uiState.update { current ->
            current.copy(
                pendingExport = NotaryPendingExport(
                    suggestedFileName = suggestedFileName,
                    rawBytes = rawBytes,
                ),
                exportNotice = null,
            )
        }
    }

    fun cancelPendingExport() {
        _uiState.update { current ->
            current.copy(
                pendingExport = null,
            )
        }
    }

    fun completeExportToUri(
        destinationUriString: String,
    ) {
        val pending = _uiState.value.pendingExport ?: return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isExporting = true,
                    pendingExport = null,
                    exportNotice = null,
                )
            }
            when (val result = proofDocumentExporter.writeBytesToUri(destinationUriString, pending.rawBytes)) {
                is Ok -> {
                    _uiState.update { current ->
                        current.copy(
                            isExporting = false,
                            exportNotice = NotaryExportNotice(
                                kind = NotaryExportNoticeKind.EXPORTED,
                                byteCount = result.value,
                            ),
                        )
                    }
                }
                is Err -> {
                    _uiState.update { current ->
                        current.copy(
                            isExporting = false,
                            exportNotice = NotaryExportNotice(
                                kind = NotaryExportNoticeKind.FAILED,
                                failure = result.failure,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun recordRawJsonCopied(
        byteCount: Int,
    ) {
        _uiState.update { current ->
            current.copy(
                exportNotice = NotaryExportNotice(
                    kind = NotaryExportNoticeKind.COPIED,
                    byteCount = byteCount,
                ),
            )
        }
    }

    fun dismissExportNotice() {
        _uiState.update { current ->
            current.copy(
                exportNotice = null,
            )
        }
    }

    private fun loadSavedConfirmedReviews() {
        viewModelScope.launch {
            when (val result = reviewRepository.listAllConfirmedReviews()) {
                is Ok -> {
                    val withIds = result.value.filter { !it.reviewId?.value.isNullOrBlank() }
                    _uiState.update { current ->
                        current.copy(
                            savedConfirmedReviews = withIds.toImmutableList(),
                        )
                    }
                }
                is Err -> Unit
            }
        }
    }

    private fun parseTab(
        rawTab: String?,
    ): NotaryProofTab {
        return when (rawTab?.trim()?.lowercase()) {
            "orders" -> NotaryProofTab.ORDERS
            "reviews" -> NotaryProofTab.REVIEWS
            else -> NotaryProofTab.BALANCE
        }
    }
}
