package com.kinetix.shop.services.notary

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RawJsonProofArrayExtractorTest {
    @Test
    fun extractsIndividualProofElementsByteForByteWithoutReencodingOrReordering() {
        val rawFirstProof = """{  "unknownFutureField" : "\u003cverifier\u003e",  "scheme": 2 , "format":"kinetix.notary.inclusion.v2", "siblings":[ {"sum":"0","hash":"0xabc\"\\"} ] }"""
        val rawSecondProof = """{"format":"kinetix.notary.inclusion.v1","extraNested":{"a":[1,2.50e+1,true,false,null]}}"""
        val envelopeJson = """{"epoch":"190","asOf":"2026-10-22T00:00:00Z","digest":"0x12","ledger":{"chainId":"84532","address":"0x11"},"proofs":[  $rawFirstProof , $rawSecondProof  ]}"""

        val extracted = RawJsonProofArrayExtractor.extractProofElements(
            envelopeJson.toByteArray(Charsets.UTF_8),
        )

        assertNotNull(extracted)
        assertEquals(2, extracted!!.size)
        assertArrayEquals(rawFirstProof.toByteArray(Charsets.UTF_8), extracted[0])
        assertArrayEquals(rawSecondProof.toByteArray(Charsets.UTF_8), extracted[1])
        assertEquals(64, RawJsonProofArrayExtractor.sha256Hex(extracted[0]).length)
    }

    @Test
    fun supportsEmptyProofsArrayAndEscapedProofsKeyAndRejectsMalformedJson() {
        val emptyPayload = """{"epoch":"190","proofs":[]}""".toByteArray(Charsets.UTF_8)
        val emptyResult = RawJsonProofArrayExtractor.extractProofElements(emptyPayload)
        assertNotNull(emptyResult)
        assertTrue(emptyResult!!.isEmpty())

        val escapedKeyProof = """{"format":"kinetix.notary.evidence.v1"}"""
        val escapedPayload = """{"pending":0,"\u0070roofs":[$escapedKeyProof]}""".toByteArray(Charsets.UTF_8)
        val escapedResult = RawJsonProofArrayExtractor.extractProofElements(escapedPayload)
        assertNotNull(escapedResult)
        assertEquals(1, escapedResult!!.size)
        assertArrayEquals(escapedKeyProof.toByteArray(Charsets.UTF_8), escapedResult.single())

        assertNull(
            RawJsonProofArrayExtractor.extractProofElements(
                """{"proofs":[]} trailing""".toByteArray(Charsets.UTF_8),
            )
        )
        assertNull(
            RawJsonProofArrayExtractor.extractProofElements(
                """{"epoch":"190"}""".toByteArray(Charsets.UTF_8),
            )
        )
        assertNull(
            RawJsonProofArrayExtractor.extractProofElements(
                """{"proofs":null}""".toByteArray(Charsets.UTF_8),
            )
        )
    }

    @Test
    fun validatesEpochAndEvidenceReferencesMatchingNotaryServiceRules() {
        assertEquals("latest", NotaryInputValidator.normalizeAndValidateEpoch(" latest "))
        assertEquals("0", NotaryInputValidator.normalizeAndValidateEpoch("0"))
        assertEquals("190", NotaryInputValidator.normalizeAndValidateEpoch("190"))
        assertEquals(Long.MAX_VALUE.toString(), NotaryInputValidator.normalizeAndValidateEpoch(Long.MAX_VALUE.toString()))

        assertNull(NotaryInputValidator.normalizeAndValidateEpoch(""))
        assertNull(NotaryInputValidator.normalizeAndValidateEpoch("0190"))
        assertNull(NotaryInputValidator.normalizeAndValidateEpoch("-1"))
        assertNull(NotaryInputValidator.normalizeAndValidateEpoch("last"))
        assertNull(NotaryInputValidator.normalizeAndValidateEpoch("9223372036854775808"))

        assertEquals("ORD-20261021-3F9A1C7B", NotaryInputValidator.normalizeAndValidateReference(" ORD-20261021-3F9A1C7B "))
        assertNull(NotaryInputValidator.normalizeAndValidateReference("   "))
        assertNull(NotaryInputValidator.normalizeAndValidateReference("ORD-\u00001"))
        assertNull(NotaryInputValidator.normalizeAndValidateReference("A".repeat(256)))
        assertEquals("A".repeat(255), NotaryInputValidator.normalizeAndValidateReference("A".repeat(255)))
        assertNull(NotaryInputValidator.normalizeAndValidateReference("é".repeat(128)))
    }
}
