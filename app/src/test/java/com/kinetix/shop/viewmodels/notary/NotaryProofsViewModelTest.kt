package com.kinetix.shop.viewmodels.notary

import androidx.lifecycle.SavedStateHandle
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.fakes.FakeNotaryRepository
import com.kinetix.shop.fakes.FakeProofDocumentExporter
import com.kinetix.shop.fakes.FakeReviewRepository
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.ids.ProductSku
import com.kinetix.shop.models.ids.ReviewId
import com.kinetix.shop.models.notary.EvidenceProofsBundle
import com.kinetix.shop.models.notary.LiabilityProofDocument
import com.kinetix.shop.models.notary.LiabilityProofsBundle
import com.kinetix.shop.models.notary.NotaryAccountKind
import com.kinetix.shop.models.notary.NotaryLedgerRef
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.models.review.ReviewSyncStatus
import com.kinetix.shop.models.review.ReviewTargetType
import com.kinetix.shop.models.review.SubmittedReviewRecord
import com.kinetix.shop.state.notary.NotaryExportNoticeKind
import com.kinetix.shop.state.notary.NotaryProofTab
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotaryProofsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleLiabilityBundle(
        rawProof: ByteArray = """{"format":"kinetix.notary.inclusion.v2","amount":"15000000"}""".toByteArray(),
    ): LiabilityProofsBundle {
        val proofBytes = RawProofBytes(
            bytes = rawProof,
            sha256Hex = "a94f21c038472930129384756102938475610293847561029384756108e12b40",
        )
        return LiabilityProofsBundle(
            epoch = "190",
            asOf = "2026-10-22T00:00:00Z",
            digest = "0x2c074903",
            ledger = NotaryLedgerRef(chainId = "84532", address = "0x1111"),
            proofs = persistentListOf(
                LiabilityProofDocument(
                    format = "kinetix.notary.inclusion.v2",
                    scheme = 2,
                    epoch = "190",
                    chainId = "84532",
                    ledgerAddress = "0x1111",
                    commitment = "0x428d",
                    amountMinor = "15000000",
                    leafIndex = "5",
                    siblingCount = 3,
                    accountKind = NotaryAccountKind.CUSTOMER_BALANCE,
                    accountHolder = "buyer-1",
                    hasCourtStatement = true,
                    suggestedFileName = "kinetix-liability-epoch-190.json",
                    rawBytes = proofBytes,
                )
            ),
            rawBundleBytes = proofBytes,
            suggestedBundleFileName = "kinetix-liability-epoch-190-bundle.json",
        )
    }

    @Test
    fun defaultInitFetchesLatestLiabilitiesAndExportsVerbatimBytes() = runTest {
        val rawDocBytes = """{  "amount" : "15000000",  "format" : "kinetix.notary.inclusion.v2"  }""".toByteArray()
        val notaryRepo = FakeNotaryRepository().apply {
            liabilityHandler = { Ok(sampleLiabilityBundle(rawDocBytes)) }
        }
        val exporter = FakeProofDocumentExporter()

        val viewModel = NotaryProofsViewModel(
            savedStateHandle = SavedStateHandle(),
            notaryRepository = notaryRepo,
            reviewRepository = FakeReviewRepository(),
            proofDocumentExporter = exporter,
        )
        advanceUntilIdle()

        assertEquals(listOf("latest"), notaryRepo.requestedEpochs)
        val loadedBundle = viewModel.uiState.value.liabilityBundle
        assertNotNull(loadedBundle)
        val proof = loadedBundle!!.proofs.single()

        viewModel.prepareExport(proof.suggestedFileName, proof.rawBytes)
        assertNotNull(viewModel.uiState.value.pendingExport)

        viewModel.completeExportToUri("content://com.android.externalstorage/document/proof.json")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.pendingExport)
        assertEquals(1, exporter.writtenExports.size)
        assertArrayEquals(rawDocBytes, exporter.writtenExports.single().second.toByteArray())
        assertEquals(NotaryExportNoticeKind.EXPORTED, viewModel.uiState.value.exportNotice?.kind)
        assertEquals(rawDocBytes.size, viewModel.uiState.value.exportNotice?.byteCount)
    }

    @Test
    fun ordersRoutePrefillsOrderNumberAndAutoFetchesOrderEvidence() = runTest {
        val notaryRepo = FakeNotaryRepository().apply {
            orderEvidenceHandler = { ref ->
                Ok(
                    EvidenceProofsBundle(
                        reference = ref,
                        proofs = persistentListOf(),
                        pendingCount = 2,
                        rawBundleBytes = RawProofBytes("""{"proofs":[],"pending":2}""".toByteArray(), "00".repeat(32)),
                        suggestedBundleFileName = "kinetix-order-bundle.json",
                    )
                )
            }
        }

        val viewModel = NotaryProofsViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "initialTab" to "orders",
                    "orderNumber" to "ORD-20261021-3F9A1C7B",
                )
            ),
            notaryRepository = notaryRepo,
            reviewRepository = FakeReviewRepository(),
            proofDocumentExporter = FakeProofDocumentExporter(),
        )
        advanceUntilIdle()

        assertEquals(NotaryProofTab.ORDERS, viewModel.uiState.value.selectedTab)
        assertEquals(listOf("ORD-20261021-3F9A1C7B"), notaryRepo.requestedOrders)
        assertEquals(2, viewModel.uiState.value.orderEvidenceBundle?.pendingCount)
    }

    @Test
    fun reviewsTabLoadsLocalConfirmedReviewsAndReportsExportWriteFailure() = runTest {
        val confirmedRecord = SubmittedReviewRecord(
            targetKey = "buyer-1:PRODUCT:order-1:SKU-1",
            principalId = PrincipalId("buyer-1"),
            orderId = OrderId("019a0000-0000-7000-8000-000000000001"),
            targetType = ReviewTargetType.PRODUCT_REVIEW,
            productSku = ProductSku("SKU-1"),
            reviewId = ReviewId("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47"),
            rating = 5,
            comment = "Great",
            syncStatus = ReviewSyncStatus.CONFIRMED,
            lastErrorCode = null,
            createdAtEpochSeconds = 1_700_000_000L,
            updatedAtEpochSeconds = 1_700_000_000L,
        )
        val reviewRepo = FakeReviewRepository().apply {
            confirmedReviewsResult = Ok(listOf(confirmedRecord))
        }
        val notaryRepo = FakeNotaryRepository().apply {
            reviewEvidenceHandler = { ref ->
                Ok(
                    EvidenceProofsBundle(
                        reference = ref,
                        proofs = persistentListOf(),
                        pendingCount = 1,
                        rawBundleBytes = RawProofBytes("""{"proofs":[],"pending":1}""".toByteArray(), "11".repeat(32)),
                        suggestedBundleFileName = "kinetix-review-bundle.json",
                    )
                )
            }
        }
        val failingExporter = FakeProofDocumentExporter().apply {
            writeHandler = { _, _ -> Err(StorageFailure(StorageFailureReason.WRITE_FAILED)) }
        }

        val viewModel = NotaryProofsViewModel(
            savedStateHandle = SavedStateHandle(mapOf("initialTab" to "reviews")),
            notaryRepository = notaryRepo,
            reviewRepository = reviewRepo,
            proofDocumentExporter = failingExporter,
        )
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.savedConfirmedReviews.size)

        viewModel.selectSavedReviewId("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47")
        advanceUntilIdle()

        assertEquals(listOf("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47"), notaryRepo.requestedReviews)
        assertEquals(1, viewModel.uiState.value.reviewEvidenceBundle?.pendingCount)

        val bundleBytes = viewModel.uiState.value.reviewEvidenceBundle!!.rawBundleBytes
        viewModel.prepareExport("proof.json", bundleBytes)
        viewModel.completeExportToUri("content://failed/proof.json")
        advanceUntilIdle()

        assertEquals(NotaryExportNoticeKind.FAILED, viewModel.uiState.value.exportNotice?.kind)
        assertEquals(StorageFailure(StorageFailureReason.WRITE_FAILED), viewModel.uiState.value.exportNotice?.failure)
    }
}
