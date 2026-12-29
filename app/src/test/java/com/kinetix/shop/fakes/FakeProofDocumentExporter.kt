package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.services.notary.ProofDocumentExporter

class FakeProofDocumentExporter : ProofDocumentExporter {
    var writeHandler: suspend (String, RawProofBytes) -> Result<Int> = { _, rawBytes ->
        Ok(rawBytes.size)
    }

    val writtenExports = mutableListOf<Pair<String, RawProofBytes>>()

    override suspend fun writeBytesToUri(
        destinationUriString: String,
        rawBytes: RawProofBytes,
    ): Result<Int> {
        writtenExports.add(destinationUriString to rawBytes)
        return writeHandler(destinationUriString, rawBytes)
    }
}
