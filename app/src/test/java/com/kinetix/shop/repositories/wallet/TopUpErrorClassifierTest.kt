package com.kinetix.shop.repositories.wallet

import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpGatewayRefusedFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.network.ApiErrorParser
import com.kinetix.shop.di.CoreModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TopUpErrorClassifierTest {
    private val classifier = TopUpErrorClassifier(
        errorParser = ApiErrorParser(CoreModule.provideJson()),
    )

    @Test
    fun classifiesEveryDocumentedTopUpCreateReadAndCancelErrorRowAccurately() {
        assertEquals(
            TopUpGatewayRefusedFailure("TOPUP-ref-1"),
            classifier.classifyCreateTopUpError(
                statusCode = 502,
                rawErrorBody = """{"error":"the payment gateway refused this top-up","referenceNumber":"TOPUP-ref-1"}""",
            ),
        )

        assertEquals(
            UnknownOutcomeFailure("GATEWAY_502"),
            classifier.classifyCreateTopUpError(
                statusCode = 502,
                rawErrorBody = "upstream connect error",
            ),
        )

        assertEquals(
            TopUpGatewayPendingFailure("TOPUP-ref-2"),
            classifier.classifyCreateTopUpError(
                statusCode = 503,
                rawErrorBody = """{"error":"the payment gateway gave no definite answer","referenceNumber":"TOPUP-ref-2"}""",
            ),
        )

        assertEquals(
            UnknownOutcomeFailure("HTTP_503"),
            classifier.classifyCreateTopUpError(
                statusCode = 503,
                rawErrorBody = """{"error":"the payment ledger could not be reached; try again"}""",
            ),
        )

        assertEquals(
            UnknownOutcomeFailure("HTTP_500"),
            classifier.classifyCreateTopUpError(
                statusCode = 500,
                rawErrorBody = """{"error":"the payment service failed to handle this request"}""",
            ),
        )

        assertEquals(
            UnknownOutcomeFailure("GATEWAY_504"),
            classifier.classifyCreateTopUpError(
                statusCode = 504,
                rawErrorBody = "upstream request timeout",
            ),
        )

        assertEquals(
            ConflictFailure("IDEMPOTENCY_KEY_REUSED"),
            classifier.classifyCreateTopUpError(
                statusCode = 409,
                rawErrorBody = """{"error":"this Idempotency-Key was already used for a different top-up"}""",
            ),
        )

        assertEquals(
            TopUpLimitExceededFailure(
                code = "TOP_UP_AMOUNT_BELOW_MINIMUM",
                limitAmount = "20000",
                referenceNumber = null,
            ),
            classifier.classifyCreateTopUpError(
                statusCode = 422,
                rawErrorBody = """{"error":"the minimum virtual-account top-up is IDR 20,000","code":"TOP_UP_AMOUNT_BELOW_MINIMUM","limit":"20000"}""",
            ),
        )

        assertEquals(
            TopUpLimitExceededFailure(
                code = "TOP_UP_AMOUNT_ABOVE_LIMIT",
                limitAmount = "2000000",
                referenceNumber = null,
            ),
            classifier.classifyCreateTopUpError(
                statusCode = 422,
                rawErrorBody = """{"error":"a single top-up is at most IDR 2,000,000","code":"TOP_UP_AMOUNT_ABOVE_LIMIT","limit":"2000000"}""",
            ),
        )

        assertEquals(
            TopUpLimitExceededFailure(
                code = "PENDING_TOP_UP_LIMIT_EXCEEDED",
                limitAmount = "1",
                referenceNumber = "TOPUP-7c1e2f0a",
            ),
            classifier.classifyCreateTopUpError(
                statusCode = 422,
                rawErrorBody = """{"error":"you already have a top-up awaiting payment","code":"PENDING_TOP_UP_LIMIT_EXCEEDED","limit":"1","referenceNumber":"TOPUP-7c1e2f0a"}""",
            ),
        )

        assertEquals(
            TopUpLimitExceededFailure(
                code = "WALLET_BALANCE_LIMIT_EXCEEDED",
                limitAmount = "2000000",
                referenceNumber = null,
            ),
            classifier.classifyCreateTopUpError(
                statusCode = 422,
                rawErrorBody = """{"error":"above limit","code":"WALLET_BALANCE_LIMIT_EXCEEDED","limit":"2000000"}""",
            ),
        )

        assertEquals(
            ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"),
            classifier.classifyCreateTopUpError(
                statusCode = 403,
                rawErrorBody = """{"error":"an account whose role is courier holds no customer wallet"}""",
            ),
        )

        assertNull(
            classifier.classifyCreateTopUpError(
                statusCode = 403,
                rawErrorBody = """{"error":"BOT_CHALLENGE_REQUIRED","challengeUrl":"/api/v1/edge/turnstile/challenge"}""",
            ),
        )

        assertNull(
            classifier.classifyWalletReadError(
                statusCode = 403,
                rawErrorBody = """{"error":"BOT_CHALLENGE_REQUIRED","challengeUrl":"/api/v1/edge/turnstile/challenge"}""",
            ),
        )

        assertNull(
            classifier.classifyCreateTopUpError(
                statusCode = 400,
                rawErrorBody = """{"error":"a virtual-account top-up needs a bank"}""",
            ),
        )

        assertEquals(
            ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"),
            classifier.classifyWalletReadError(
                statusCode = 403,
                rawErrorBody = """{"error":"an account whose role is seller holds no customer wallet"}""",
            ),
        )

        assertEquals(
            NotFoundFailure("TOP_UP_NOT_FOUND"),
            classifier.classifyWalletReadError(
                statusCode = 404,
                rawErrorBody = """{"error":"no top-up TOPUP-1 belongs to this account"}""",
            ),
        )

        assertEquals(
            TopUpNotCancellableFailure(
                referenceNumber = "TOPUP-7c1e2f0a",
                currentStatus = "SUCCESS",
            ),
            classifier.classifyCancelTopUpError(
                statusCode = 409,
                rawErrorBody = """{"error":"top-up TOPUP-7c1e2f0a is already SUCCESS and cannot be cancelled","code":"TOP_UP_NOT_CANCELLABLE","referenceNumber":"TOPUP-7c1e2f0a","status":"SUCCESS"}""",
            ),
        )

        assertEquals(
            UnavailableFailure(
                code = "TOP_UP_CANCEL_UNAVAILABLE",
                retryAfterSeconds = null,
            ),
            classifier.classifyCancelTopUpError(
                statusCode = 503,
                rawErrorBody = """{"error":"the payment gateway could not confirm cancellation","referenceNumber":"TOPUP-7c1e2f0a"}""",
            ),
        )

        assertEquals(
            NotFoundFailure("TOP_UP_NOT_FOUND"),
            classifier.classifyCancelTopUpError(
                statusCode = 404,
                rawErrorBody = """{"error":"no top-up TOPUP-1 belongs to this account"}""",
            ),
        )

        assertEquals(
            ForbiddenFailure("CUSTOMER_ROLE_REQUIRED"),
            classifier.classifyCancelTopUpError(
                statusCode = 403,
                rawErrorBody = """{"error":"an account whose role is seller holds no customer wallet"}""",
            ),
        )
    }
}
