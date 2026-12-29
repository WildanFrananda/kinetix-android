package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.failure.CheckoutAddressNotPlacedFailure
import com.kinetix.shop.core.failure.CheckoutKeyReusedFailure
import com.kinetix.shop.core.failure.CheckoutRollbackReasonCategory
import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.failure.CheckoutTierRefusedFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.di.CoreModule
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckoutErrorClassifierTest {
    private val classifier = CheckoutErrorClassifier(
        errorParser = ApiErrorParser(CoreModule.provideJson()),
    )

    @Test
    fun classifiesEveryDocumentedCheckoutAndEdgeRowAccuratelyAsTable() {
        val cases = listOf(
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-1","rolledBack":true,"reason":"voucher: already used"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-1",
                        rolledBack = true,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.VOUCHER,
                    ),
                    orderNumber = "ORD-1",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-2","rolledBack":true,"reason":"flash sale 99: quota gone"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-2",
                        rolledBack = true,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.FLASH_SALE,
                    ),
                    orderNumber = "ORD-2",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-3","rolledBack":true,"replayed":true,"reason":"stock for KOPI-ARABIKA-250: empty"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-3",
                        rolledBack = true,
                        replayed = true,
                        reasonCategory = CheckoutRollbackReasonCategory.STOCK,
                    ),
                    orderNumber = "ORD-3",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-4","rolledBack":true,"reason":"escrow: insufficient balance"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-4",
                        rolledBack = true,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.ESCROW,
                    ),
                    orderNumber = "ORD-4",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLED_BACK","orderNumber":"ORD-5","rolledBack":true,"reason":"fulfilment: warehouse rejected"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-5",
                        rolledBack = true,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.FULFILMENT,
                    ),
                    orderNumber = "ORD-5",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_ROLLBACK_PENDING","orderNumber":"ORD-6","rolledBack":false,"reason":"this checkout was taken over and is being unwound"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-6",
                        rolledBack = false,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.GENERAL,
                    ),
                    orderNumber = "ORD-6",
                ),
            ),
            Triple(
                503,
                """{"error":"CHECKOUT_DEPENDENCY_UNAVAILABLE","orderNumber":"ORD-7","rolledBack":true,"reason":"a service did not answer"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_SPENT,
                    failure = CheckoutRolledBackFailure(
                        orderNumber = "ORD-7",
                        rolledBack = true,
                        replayed = false,
                        reasonCategory = CheckoutRollbackReasonCategory.DEPENDENCY_UNAVAILABLE,
                    ),
                    orderNumber = "ORD-7",
                ),
            ),
            Triple(
                409,
                """{"error":"CHECKOUT_IN_PROGRESS","orderNumber":"ORD-8","message":"still running"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("CHECKOUT_IN_PROGRESS"),
                    orderNumber = "ORD-8",
                ),
            ),
            Triple(
                409,
                """{"error":"IDEMPOTENCY_IN_PROGRESS","message":"already in progress"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("IDEMPOTENCY_IN_PROGRESS"),
                    orderNumber = null,
                ),
            ),
            Triple(
                500,
                """{"error":"INTERNAL_ERROR","message":"something went wrong"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("INTERNAL_ERROR"),
                ),
            ),
            Triple(
                503,
                """{"error":"DATABASE_UNAVAILABLE","message":"db down"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("DATABASE_UNAVAILABLE"),
                ),
            ),
            Triple(
                503,
                """{"error":"API_UNAVAILABLE","message":"upstream unreachable"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("API_UNAVAILABLE"),
                ),
            ),
            Triple(
                502,
                "upstream connect error",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("GATEWAY_502"),
                ),
            ),
            Triple(
                503,
                "upstream unavailable",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("GATEWAY_503"),
                ),
            ),
            Triple(
                504,
                "upstream request timeout",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.OUTCOME_UNKNOWN,
                    failure = UnknownOutcomeFailure("GATEWAY_504"),
                ),
            ),
            Triple(
                422,
                """{"error":"IDEMPOTENCY_KEY_REUSED","orderNumber":"ORD-9"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_REUSED,
                    failure = CheckoutKeyReusedFailure("ORD-9"),
                    orderNumber = "ORD-9",
                ),
            ),
            Triple(
                400,
                """{"error":"RECIPIENT_REQUIRED","field":"recipientPhone","message":"required"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ValidationFailure(code = "RECIPIENT_REQUIRED", field = "recipientPhone"),
                ),
            ),
            Triple(
                400,
                """{"error":"SHIPPING_TIER_UNKNOWN","requestedTier":"KINETIX_EXPRESS","availableTiers":["KINETIX_REGULAR"]}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutTierRefusedFailure(
                        code = "SHIPPING_TIER_UNKNOWN",
                        requestedTier = "KINETIX_EXPRESS",
                        availableTiers = persistentListOf("KINETIX_REGULAR"),
                    ),
                ),
            ),
            Triple(
                403,
                """{"error":"BOT_CHALLENGE_REQUIRED","challengeUrl":"/api/v1/edge/turnstile/challenge"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ForbiddenFailure(
                        code = "BOT_CHALLENGE_REQUIRED",
                        challengeUrl = "/api/v1/edge/turnstile/challenge",
                    ),
                ),
            ),
            Triple(
                404,
                """{"error":"PRODUCT_NOT_IN_CATALOG","productId":"SKU-1"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = NotFoundFailure("PRODUCT_NOT_IN_CATALOG"),
                ),
            ),
            Triple(
                409,
                """{"error":"MERCHANT_NOT_TRADING","message":"suspended"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ConflictFailure("MERCHANT_NOT_TRADING"),
                ),
            ),
            Triple(
                422,
                """{"error":"CART_EMPTY","message":"empty"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ValidationFailure("CART_EMPTY"),
                ),
            ),
            Triple(
                422,
                """{"error":"CART_SPANS_TWO_MERCHANTS","merchantCount":2}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = ValidationFailure("CART_SPANS_TWO_MERCHANTS"),
                ),
            ),
            Triple(
                422,
                """{"error":"SHIPPING_ADDRESS_NOT_PLACED","reason":"AMBIGUOUS"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutAddressNotPlacedFailure("AMBIGUOUS"),
                ),
            ),
            Triple(
                422,
                """{"error":"SHIPPING_TIER_NOT_ESTABLISHED","requestedTier":"KINETIX_INSTANT","availableTiers":["KINETIX_SAMEDAY","KINETIX_REGULAR"]}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutTierRefusedFailure(
                        code = "SHIPPING_TIER_NOT_ESTABLISHED",
                        requestedTier = "KINETIX_INSTANT",
                        availableTiers = persistentListOf("KINETIX_SAMEDAY", "KINETIX_REGULAR"),
                    ),
                ),
            ),
            Triple(
                429,
                """{"error":"WAITING_ROOM_QUEUED","position":8,"ahead":7,"totalQueued":25,"pollAfterSeconds":6}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = CheckoutWaitingRoomFailure(
                        position = 8,
                        ahead = 7,
                        totalQueued = 25,
                        pollAfterSeconds = 6,
                    ),
                ),
            ),
            Triple(
                429,
                """{"error":"TOO_MANY_REQUESTS","retryAfterSeconds":30}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = RateLimitedFailure(retryAfterSeconds = 30),
                ),
            ),
            Triple(
                502,
                """{"error":"SHIPPING_QUOTE_MALFORMED","message":"fault"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = UnavailableFailure("SHIPPING_QUOTE_MALFORMED", null),
                ),
            ),
            Triple(
                502,
                """{"error":"SHIPPING_FEE_CONTRADICTED","message":"fault"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = UnavailableFailure("SHIPPING_FEE_CONTRADICTED", null),
                ),
            ),
            Triple(
                502,
                """{"error":"ORDER_AMOUNTS_UNCHARGEABLE","message":"fault"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_REFUSED,
                    failure = UnavailableFailure("ORDER_AMOUNTS_UNCHARGEABLE", null),
                ),
            ),
            Triple(
                503,
                """{"error":"CART_UNAVAILABLE","message":"later"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = UnavailableFailure("CART_UNAVAILABLE", null),
                ),
            ),
            Triple(
                503,
                """{"error":"SHIPPING_UNAVAILABLE","message":"later"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = UnavailableFailure("SHIPPING_UNAVAILABLE", null),
                ),
            ),
            Triple(
                503,
                """{"error":"PRICING_UNAVAILABLE","message":"later"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = UnavailableFailure("PRICING_UNAVAILABLE", null),
                ),
            ),
            Triple(
                503,
                """{"error":"ADDRESS_LOOKUP_UNAVAILABLE","message":"later"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = UnavailableFailure("ADDRESS_LOOKUP_UNAVAILABLE", null),
                ),
            ),
            Triple(
                503,
                """{"error":"FEATURE_DISABLED","message":"maintenance"}""",
                CheckoutErrorClassification(
                    disposition = CheckoutKeyDisposition.KEY_UNUSED_UNAVAILABLE,
                    failure = UnavailableFailure("FEATURE_DISABLED", null),
                ),
            ),
        )

        cases.forEach { (status, body, expected) ->
            assertEquals(
                "Mismatch for HTTP $status body=$body",
                expected,
                classifier.classify(
                    statusCode = status,
                    rawErrorBody = body,
                ),
            )
        }
    }
}
