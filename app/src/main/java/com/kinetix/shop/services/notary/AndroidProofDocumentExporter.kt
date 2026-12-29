package com.kinetix.shop.services.notary

import android.content.Context
import androidx.core.net.toUri
import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.notary.RawProofBytes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class AndroidProofDocumentExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProofDocumentExporter {
    override suspend fun writeBytesToUri(
        destinationUriString: String,
        rawBytes: RawProofBytes,
    ): Result<Int> {
        return withContext(ioDispatcher) {
            try {
                val uri = destinationUriString.toUri()
                val payload = rawBytes.toByteArray()
                val stream = context.contentResolver.openOutputStream(uri, "wt")
                    ?: return@withContext Err(StorageFailure(StorageFailureReason.WRITE_FAILED))
                stream.use { output ->
                    output.write(payload)
                    output.flush()
                }
                Ok(payload.size)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                Err(StorageFailure(StorageFailureReason.WRITE_FAILED))
            }
        }
    }
}
