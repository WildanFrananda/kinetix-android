package com.kinetix.shop.services.notary

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notary.RawProofBytes

interface ProofDocumentExporter {
    suspend fun writeBytesToUri(
        destinationUriString: String,
        rawBytes: RawProofBytes,
    ): Result<Int>
}
