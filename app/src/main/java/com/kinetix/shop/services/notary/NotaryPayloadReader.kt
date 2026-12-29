package com.kinetix.shop.services.notary

import com.kinetix.shop.core.concurrency.IoDispatcher
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody

@Singleton
class NotaryPayloadReader @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun readBoundedBytes(
        body: ResponseBody,
        maxBytes: Int = NetworkPolicy.NOTARY_MAX_PROOF_BUNDLE_BYTES,
    ): Result<ByteArray> {
        return withContext(ioDispatcher) {
            try {
                body.use { responseBody ->
                    val input = responseBody.byteStream()
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalRead = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) {
                            break
                        }
                        totalRead += read
                        if (totalRead > maxBytes) {
                            return@withContext Err(UnreadableAnswerFailure())
                        }
                        output.write(buffer, 0, read)
                    }
                    Ok(output.toByteArray())
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: SocketTimeoutException) {
                Err(TimeoutFailure)
            } catch (_: IOException) {
                Err(NetworkFailure())
            } catch (_: Exception) {
                Err(UnreadableAnswerFailure())
            }
        }
    }
}
