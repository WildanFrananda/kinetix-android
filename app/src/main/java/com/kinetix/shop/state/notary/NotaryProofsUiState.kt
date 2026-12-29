package com.kinetix.shop.state.notary

import androidx.compose.runtime.Immutable
import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.models.notary.EvidenceProofsBundle
import com.kinetix.shop.models.notary.LiabilityProofsBundle
import com.kinetix.shop.models.review.SubmittedReviewRecord
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class NotaryProofsUiState(
    val selectedTab: NotaryProofTab = NotaryProofTab.BALANCE,
    val epochInput: String = "latest",
    val isLoadingLiability: Boolean = false,
    val liabilityBundle: LiabilityProofsBundle? = null,
    val liabilityFailure: Failure? = null,
    val orderNumberInput: String = "",
    val isLoadingOrderEvidence: Boolean = false,
    val orderEvidenceBundle: EvidenceProofsBundle? = null,
    val orderEvidenceFailure: Failure? = null,
    val reviewIdInput: String = "",
    val savedConfirmedReviews: ImmutableList<SubmittedReviewRecord> = persistentListOf(),
    val isLoadingReviewEvidence: Boolean = false,
    val reviewEvidenceBundle: EvidenceProofsBundle? = null,
    val reviewEvidenceFailure: Failure? = null,
    val isExporting: Boolean = false,
    val pendingExport: NotaryPendingExport? = null,
    val exportNotice: NotaryExportNotice? = null,
)
