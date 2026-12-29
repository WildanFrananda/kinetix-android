package com.kinetix.shop.repositories.notary

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.core.network.HttpFailureMapper
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.di.CoreModule
import com.kinetix.shop.fakes.FakeNotaryApiService
import com.kinetix.shop.fakes.FakeSessionRepository
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.models.ids.AccountId
import com.kinetix.shop.models.ids.PrincipalId
import com.kinetix.shop.models.notary.NotaryAccountKind
import com.kinetix.shop.models.notary.NotaryEvidenceStream
import com.kinetix.shop.services.notary.NotaryErrorClassifier
import com.kinetix.shop.services.notary.NotaryPayloadReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class NotaryRepositoryImplTest {
    private val json = CoreModule.provideJson()
    private val errorParser = ApiErrorParser(json)
    private val safeApiCaller = SafeApiCaller(HttpFailureMapper(errorParser))
    private val errorClassifier = NotaryErrorClassifier(errorParser)
    private val signedInSession = StoredSession(
        accessToken = "acc-token",
        refreshToken = "ref-token",
        expiresAtEpochSeconds = 4_000_000_000L,
        accountId = AccountId(12L),
        principalId = PrincipalId("0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f"),
        email = "buyer@kinetix.test",
        role = "customer",
    )

    private fun createRepository(
        apiService: FakeNotaryApiService,
    ): NotaryRepositoryImpl {
        return NotaryRepositoryImpl(
            apiService = apiService,
            safeApiCaller = safeApiCaller,
            sessionRepository = FakeSessionRepository(signedInSession),
            payloadReader = NotaryPayloadReader(UnconfinedTestDispatcher()),
            errorClassifier = errorClassifier,
            json = json,
        )
    }

    @Test
    fun getLiabilityProofsPreservesExactProofBytesAndParsesMetadata() = runTest {
        val rawProofJson = """{  "extraVerifierField" : "\u003ckept\u003e", "statement":{"court":"0x2222222222222222222222222222222222222222","signature":"0x5432"},"account":{"holder":"0f8b6c1e-5a2d-4c3b-9e7f-1a2b3c4d5e6f","kind":"customer_balance","salt":"0xc47d","secret":"0x5e5e"},"siblings":[{"hash":"0x4cbf","sum":"0"},{"hash":"0x8500","sum":"0"}],"index":"5","amount":"15000000","commitment":"0x428d","epoch":"190","ledger":"0x1111111111111111111111111111111111111111","chainId":"84532","scheme":2,"format":"kinetix.notary.inclusion.v2"  }"""
        val wireBody = """{"epoch":"190","asOf":"2026-10-22T00:00:00Z","digest":"0x2c0749","ledger":{"chainId":"84532","address":"0x1111111111111111111111111111111111111111"},"proofs":[ $rawProofJson ]}"""
        val apiService = FakeNotaryApiService().apply {
            liabilityHandler = { token, epoch ->
                assertEquals("Bearer acc-token", token)
                assertEquals("latest", epoch)
                Response.success(wireBody.toResponseBody("application/json".toMediaType()))
            }
        }

        val result = createRepository(apiService).getLiabilityProofs(" latest ")

        assertTrue(result is Ok)
        val bundle = (result as Ok).value
        assertEquals("190", bundle.epoch)
        assertEquals("84532", bundle.ledger.chainId)
        assertArrayEquals(wireBody.toByteArray(Charsets.UTF_8), bundle.rawBundleBytes.toByteArray())
        assertEquals(1, bundle.proofs.size)

        val proof = bundle.proofs.single()
        assertEquals(NotaryAccountKind.CUSTOMER_BALANCE, proof.accountKind)
        assertEquals("15000000", proof.amountMinor)
        assertEquals("5", proof.leafIndex)
        assertEquals(2, proof.siblingCount)
        assertTrue(proof.hasCourtStatement)
        assertArrayEquals(rawProofJson.toByteArray(Charsets.UTF_8), proof.rawBytes.toByteArray())
        assertEquals(rawProofJson, proof.rawBytes.utf8Text())
    }

    @Test
    fun getLiabilityProofsHandlesEmptyProofsAndValidatesEpochClientSide() = runTest {
        val emptyWire = """{"epoch":"190","asOf":"2026-10-22T00:00:00Z","digest":"0x2c07","ledger":{"chainId":"84532","address":"0x1111"},"proofs":[]}"""
        val apiService = FakeNotaryApiService().apply {
            liabilityHandler = { _, _ ->
                Response.success(emptyWire.toResponseBody("application/json".toMediaType()))
            }
        }
        val repository = createRepository(apiService)

        val invalidResult = repository.getLiabilityProofs("0190")
        assertTrue(invalidResult is Err)
        assertEquals(
            ClientValidationFailure(ClientValidationReason.NOTARY_EPOCH_INVALID),
            (invalidResult as Err).failure,
        )
        assertTrue(apiService.requestedEpochs.isEmpty())

        val okEmpty = repository.getLiabilityProofs("190")
        assertTrue(okEmpty is Ok)
        assertTrue((okEmpty as Ok).value.proofs.isEmpty())
    }

    @Test
    fun getOrderAndReviewEvidencePreserveBytesAndPendingCounts() = runTest {
        val rawLifecycle = """{"format":"kinetix.notary.evidence.v1","scheme":1,"chainId":"84532","registry":"0x4444","batch":{"stream":"order_lifecycle","number":"42","previousDigest":"0x11","root":"0x22","leafCount":"7","throughTransaction":"5529880","throughSequence":"0","closedAt":"1792627200","digest":"0x33"},"record":{"transaction":"5529874","sequence":"2","lifecycle":{"orderNumber":"ORD-20261021-3F9A1C7B","kind":1,"fromStatus":1,"toStatus":2,"returnNumber":"","returnStatus":0,"actorKind":5,"actorPrincipalId":"","buyerPrincipalId":"b1","merchantPrincipalId":"m1","occurredAt":"2026-10-21T03:15:42Z"}},"salt":"0xdc","index":"4","siblings":["0xaa","0xbb"]}"""
        val orderWire = """{"proofs":[$rawLifecycle],"pending":1}"""
        val reviewWire = """{"proofs":[],"pending":1}"""

        val apiService = FakeNotaryApiService().apply {
            orderEvidenceHandler = { _, order ->
                assertEquals("ORD-20261021-3F9A1C7B", order)
                Response.success(orderWire.toResponseBody("application/json".toMediaType()))
            }
            reviewEvidenceHandler = { _, reviewId ->
                assertEquals("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47", reviewId)
                Response.success(reviewWire.toResponseBody("application/json".toMediaType()))
            }
        }
        val repository = createRepository(apiService)

        val orderResult = repository.getOrderEvidenceProofs("ORD-20261021-3F9A1C7B")
        assertTrue(orderResult is Ok)
        val orderBundle = (orderResult as Ok).value
        assertEquals(1, orderBundle.pendingCount)
        assertEquals(1, orderBundle.proofs.size)
        assertEquals(NotaryEvidenceStream.ORDER_LIFECYCLE, orderBundle.proofs.single().stream)
        assertArrayEquals(rawLifecycle.toByteArray(Charsets.UTF_8), orderBundle.proofs.single().rawBytes.toByteArray())

        val reviewResult = repository.getReviewEvidenceProofs("5e8a2c4f-1b7d-4e9a-8c3f-2d6b9a0e1f47")
        assertTrue(reviewResult is Ok)
        val reviewBundle = (reviewResult as Ok).value
        assertTrue(reviewBundle.proofs.isEmpty())
        assertEquals(1, reviewBundle.pendingCount)
    }

    @Test
    fun classifiesAllDocumentedNotaryErrorCodesIncluding410AbandonedAnd500Disagreement() = runTest {
        val cases = listOf(
            Triple(400, """{"error":"invalid_epoch","message":"bad"}""", ValidationFailure("INVALID_EPOCH")),
            Triple(400, """{"error":"invalid_reference","message":"bad"}""", ValidationFailure("INVALID_REFERENCE")),
            Triple(404, """{"error":"epoch_not_found","message":"none"}""", NotFoundFailure("EPOCH_NOT_FOUND")),
            Triple(404, """{"error":"no_evidence","message":"none"}""", NotFoundFailure("NO_EVIDENCE")),
            Triple(409, """{"error":"epoch_not_final","message":"wait"}""", ConflictFailure("EPOCH_NOT_FINAL")),
            Triple(410, """{"error":"epoch_abandoned","message":"gone"}""", ConflictFailure("EPOCH_ABANDONED")),
            Triple(500, """{"error":"disagreement","message":"bad"}""", UnavailableFailure("NOTARY_DISAGREEMENT", null)),
            Triple(500, """{"error":"internal","message":"bad"}""", UnavailableFailure("NOTARY_INTERNAL", null)),
            Triple(503, """{"error":"identity_unavailable","message":"down"}""", UnavailableFailure("IDENTITY_UNAVAILABLE", null)),
            Triple(503, """{"error":"signer_unavailable","message":"down"}""", UnavailableFailure("SIGNER_UNAVAILABLE", null)),
            Triple(503, """{"error":"chain_unavailable","message":"down"}""", UnavailableFailure("CHAIN_UNAVAILABLE", null)),
            Triple(503, """{"error":"unavailable","message":"down"}""", UnavailableFailure("NOTARY_UNAVAILABLE", null)),
        )

        cases.forEach { (status, body, expectedFailure) ->
            val apiService = FakeNotaryApiService().apply {
                liabilityHandler = { _, _ ->
                    Response.error(status, body.toResponseBody("application/json".toMediaType()))
                }
            }
            val result = createRepository(apiService).getLiabilityProofs("latest")
            assertTrue("Expected Err for status $status body $body", result is Err)
            assertEquals(expectedFailure, (result as Err).failure)
        }
    }
}
