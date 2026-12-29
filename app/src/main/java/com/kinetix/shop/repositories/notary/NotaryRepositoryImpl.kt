package com.kinetix.shop.repositories.notary

import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.network.SafeApiCaller
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.dto.notary.EvidenceProofDocumentDto
import com.kinetix.shop.dto.notary.EvidenceProofsEnvelopeDto
import com.kinetix.shop.dto.notary.LiabilityProofDocumentDto
import com.kinetix.shop.dto.notary.LiabilityProofsEnvelopeDto
import com.kinetix.shop.models.notary.EvidenceProofDocument
import com.kinetix.shop.models.notary.EvidenceProofsBundle
import com.kinetix.shop.models.notary.LiabilityProofDocument
import com.kinetix.shop.models.notary.LiabilityProofsBundle
import com.kinetix.shop.models.notary.NotaryAccountKind
import com.kinetix.shop.models.notary.NotaryEvidenceStream
import com.kinetix.shop.models.notary.NotaryLedgerRef
import com.kinetix.shop.models.notary.RawProofBytes
import com.kinetix.shop.repositories.auth.SessionRepository
import com.kinetix.shop.services.notary.NotaryErrorClassifier
import com.kinetix.shop.services.notary.NotaryInputValidator
import com.kinetix.shop.services.notary.NotaryPayloadReader
import com.kinetix.shop.services.notary.RawJsonProofArrayExtractor
import com.kinetix.shop.services.remote.NotaryApiService
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Singleton
class NotaryRepositoryImpl @Inject constructor(
    private val apiService: NotaryApiService,
    private val safeApiCaller: SafeApiCaller,
    private val sessionRepository: SessionRepository,
    private val payloadReader: NotaryPayloadReader,
    private val errorClassifier: NotaryErrorClassifier,
    private val json: Json,
) : NotaryRepository {
    override suspend fun getLiabilityProofs(
        epoch: String,
    ): Result<LiabilityProofsBundle> {
        val normalizedEpoch = NotaryInputValidator.normalizeAndValidateEpoch(epoch)
            ?: return Err(ClientValidationFailure(ClientValidationReason.NOTARY_EPOCH_INVALID))

        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getLiabilityProofs(
                        bearerToken = "Bearer ${session.accessToken}",
                        epoch = normalizedEpoch,
                    )
                },
                onErrorOverride = errorClassifier::classify,
                transform = { body ->
                    when (val bytesResult = payloadReader.readBoundedBytes(body)) {
                        is Err -> bytesResult
                        is Ok -> decodeLiabilityBundle(bytesResult.value)
                    }
                },
            )
        }
    }

    override suspend fun getOrderEvidenceProofs(
        orderNumber: String,
    ): Result<EvidenceProofsBundle> {
        val normalizedReference = NotaryInputValidator.normalizeAndValidateReference(orderNumber)
            ?: return Err(ClientValidationFailure(ClientValidationReason.NOTARY_ORDER_REFERENCE_INVALID))

        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getOrderEvidenceProofs(
                        bearerToken = "Bearer ${session.accessToken}",
                        orderNumber = normalizedReference,
                    )
                },
                onErrorOverride = errorClassifier::classify,
                transform = { body ->
                    when (val bytesResult = payloadReader.readBoundedBytes(body)) {
                        is Err -> bytesResult
                        is Ok -> decodeEvidenceBundle(
                            reference = normalizedReference,
                            filePrefix = "order",
                            rawBytes = bytesResult.value,
                        )
                    }
                },
            )
        }
    }

    override suspend fun getReviewEvidenceProofs(
        reviewId: String,
    ): Result<EvidenceProofsBundle> {
        val normalizedReference = NotaryInputValidator.normalizeAndValidateReference(reviewId)
            ?: return Err(ClientValidationFailure(ClientValidationReason.NOTARY_REVIEW_REFERENCE_INVALID))

        return sessionRepository.withValidSession { session ->
            safeApiCaller.execute(
                call = {
                    apiService.getReviewEvidenceProofs(
                        bearerToken = "Bearer ${session.accessToken}",
                        reviewId = normalizedReference,
                    )
                },
                onErrorOverride = errorClassifier::classify,
                transform = { body ->
                    when (val bytesResult = payloadReader.readBoundedBytes(body)) {
                        is Err -> bytesResult
                        is Ok -> decodeEvidenceBundle(
                            reference = normalizedReference,
                            filePrefix = "review",
                            rawBytes = bytesResult.value,
                        )
                    }
                },
            )
        }
    }

    private fun decodeLiabilityBundle(
        rawBytes: ByteArray,
    ): Result<LiabilityProofsBundle> {
        val rawProofElements = RawJsonProofArrayExtractor.extractProofElements(rawBytes)
            ?: return Err(UnreadableAnswerFailure())
        val envelope = try {
            json.decodeFromString(
                LiabilityProofsEnvelopeDto.serializer(),
                rawBytes.toString(Charsets.UTF_8),
            )
        } catch (_: SerializationException) {
            return Err(UnreadableAnswerFailure())
        } catch (_: IllegalArgumentException) {
            return Err(UnreadableAnswerFailure())
        }

        if (rawProofElements.size != envelope.proofs.size) {
            return Err(UnreadableAnswerFailure())
        }

        val safeEpoch = NotaryInputValidator.sanitizeFileNameToken(envelope.epoch, maxLength = 24)
        val documents = mutableListOf<LiabilityProofDocument>()

        for (rawElementBytes in rawProofElements) {
            val dto = try {
                json.decodeFromString(
                    LiabilityProofDocumentDto.serializer(),
                    rawElementBytes.toString(Charsets.UTF_8),
                )
            } catch (_: SerializationException) {
                return Err(UnreadableAnswerFailure())
            } catch (_: IllegalArgumentException) {
                return Err(UnreadableAnswerFailure())
            }
            val accountKind = mapAccountKind(dto.account?.kind)
            val safeKind = NotaryInputValidator.sanitizeFileNameToken(
                dto.account?.kind ?: "account",
                maxLength = 24,
            )
            val safeLeaf = NotaryInputValidator.sanitizeFileNameToken(dto.index, maxLength = 16)
            documents.add(
                LiabilityProofDocument(
                    format = dto.format,
                    scheme = dto.scheme,
                    epoch = dto.epoch,
                    chainId = dto.chainId,
                    ledgerAddress = dto.ledger,
                    commitment = dto.commitment,
                    amountMinor = dto.amount,
                    leafIndex = dto.index,
                    siblingCount = dto.siblings.size,
                    accountKind = accountKind,
                    accountHolder = dto.account?.holder,
                    hasCourtStatement = dto.statement != null,
                    suggestedFileName = "kinetix-liability-epoch-$safeEpoch-$safeKind-leaf-$safeLeaf.json",
                    rawBytes = RawProofBytes(
                        bytes = rawElementBytes,
                        sha256Hex = RawJsonProofArrayExtractor.sha256Hex(rawElementBytes),
                    ),
                )
            )
        }

        return Ok(
            LiabilityProofsBundle(
                epoch = envelope.epoch,
                asOf = envelope.asOf,
                digest = envelope.digest,
                ledger = NotaryLedgerRef(
                    chainId = envelope.ledger.chainId,
                    address = envelope.ledger.address,
                ),
                proofs = documents.toImmutableList(),
                rawBundleBytes = RawProofBytes(
                    bytes = rawBytes,
                    sha256Hex = RawJsonProofArrayExtractor.sha256Hex(rawBytes),
                ),
                suggestedBundleFileName = "kinetix-liability-epoch-$safeEpoch-bundle.json",
            )
        )
    }

    private fun decodeEvidenceBundle(
        reference: String,
        filePrefix: String,
        rawBytes: ByteArray,
    ): Result<EvidenceProofsBundle> {
        val rawProofElements = RawJsonProofArrayExtractor.extractProofElements(rawBytes)
            ?: return Err(UnreadableAnswerFailure())
        val envelope = try {
            json.decodeFromString(
                EvidenceProofsEnvelopeDto.serializer(),
                rawBytes.toString(Charsets.UTF_8),
            )
        } catch (_: SerializationException) {
            return Err(UnreadableAnswerFailure())
        } catch (_: IllegalArgumentException) {
            return Err(UnreadableAnswerFailure())
        }

        if (rawProofElements.size != envelope.proofs.size || envelope.pending < 0) {
            return Err(UnreadableAnswerFailure())
        }

        val safeRef = NotaryInputValidator.sanitizeFileNameToken(reference, maxLength = 36)
        val documents = mutableListOf<EvidenceProofDocument>()

        for (rawElementBytes in rawProofElements) {
            val dto = try {
                json.decodeFromString(
                    EvidenceProofDocumentDto.serializer(),
                    rawElementBytes.toString(Charsets.UTF_8),
                )
            } catch (_: SerializationException) {
                return Err(UnreadableAnswerFailure())
            } catch (_: IllegalArgumentException) {
                return Err(UnreadableAnswerFailure())
            }
            val stream = mapEvidenceStream(dto.batch.stream)
            val safeStream = NotaryInputValidator.sanitizeFileNameToken(dto.batch.stream, maxLength = 20)
            val safeBatch = NotaryInputValidator.sanitizeFileNameToken(dto.batch.number, maxLength = 16)
            val safeLeaf = NotaryInputValidator.sanitizeFileNameToken(dto.index, maxLength = 16)
            val occurredAtIso = dto.record.lifecycle?.occurredAt?.takeIf { it.isNotBlank() }
                ?: dto.record.delivery?.deliveredAt?.takeIf { it.isNotBlank() }
                ?: dto.record.review?.createdAt?.takeIf { it.isNotBlank() }
            val orderNumber = dto.record.lifecycle?.orderNumber?.takeIf { it.isNotBlank() }
                ?: dto.record.delivery?.orderNumber?.takeIf { it.isNotBlank() }
                ?: dto.record.review?.orderId?.takeIf { it.isNotBlank() }

            documents.add(
                EvidenceProofDocument(
                    format = dto.format,
                    scheme = dto.scheme,
                    chainId = dto.chainId,
                    registryAddress = dto.registry,
                    stream = stream,
                    batchNumber = dto.batch.number,
                    batchDigest = dto.batch.digest,
                    batchClosedAtEpochSeconds = dto.batch.closedAt,
                    leafIndex = dto.index,
                    siblingCount = dto.siblings.size,
                    transactionId = dto.record.transaction,
                    sequence = dto.record.sequence,
                    orderNumber = orderNumber,
                    reviewId = dto.record.review?.reviewId?.takeIf { it.isNotBlank() },
                    rating = dto.record.review?.rating?.takeIf { it > 0 },
                    occurredAtIso = occurredAtIso,
                    suggestedFileName = "kinetix-$filePrefix-$safeRef-$safeStream-b$safeBatch-leaf-$safeLeaf.json",
                    rawBytes = RawProofBytes(
                        bytes = rawElementBytes,
                        sha256Hex = RawJsonProofArrayExtractor.sha256Hex(rawElementBytes),
                    ),
                )
            )
        }

        return Ok(
            EvidenceProofsBundle(
                reference = reference,
                proofs = documents.toImmutableList(),
                pendingCount = envelope.pending,
                rawBundleBytes = RawProofBytes(
                    bytes = rawBytes,
                    sha256Hex = RawJsonProofArrayExtractor.sha256Hex(rawBytes),
                ),
                suggestedBundleFileName = "kinetix-$filePrefix-$safeRef-bundle.json",
            )
        )
    }

    private fun mapAccountKind(
        rawKind: String?,
    ): NotaryAccountKind {
        return when (rawKind) {
            "customer_balance" -> NotaryAccountKind.CUSTOMER_BALANCE
            "merchant_available" -> NotaryAccountKind.MERCHANT_AVAILABLE
            "merchant_pending_escrow" -> NotaryAccountKind.MERCHANT_PENDING_ESCROW
            "driver_available" -> NotaryAccountKind.DRIVER_AVAILABLE
            "driver_pending_escrow" -> NotaryAccountKind.DRIVER_PENDING_ESCROW
            "suspense_available" -> NotaryAccountKind.SUSPENSE_AVAILABLE
            "suspense_pending_escrow" -> NotaryAccountKind.SUSPENSE_PENDING_ESCROW
            else -> NotaryAccountKind.UNKNOWN
        }
    }

    private fun mapEvidenceStream(
        rawStream: String,
    ): NotaryEvidenceStream {
        return when (rawStream) {
            "order_lifecycle" -> NotaryEvidenceStream.ORDER_LIFECYCLE
            "delivery" -> NotaryEvidenceStream.DELIVERY
            "review" -> NotaryEvidenceStream.REVIEW
            else -> NotaryEvidenceStream.UNKNOWN
        }
    }
}
