package com.kinetix.shop.ui.components

import com.kinetix.shop.R
import com.kinetix.shop.core.failure.AdminAccountNotSupportedFailure
import com.kinetix.shop.core.failure.ChallengeSpentFailure
import com.kinetix.shop.core.failure.CheckoutAddressNotPlacedFailure
import com.kinetix.shop.core.failure.CheckoutKeyReusedFailure
import com.kinetix.shop.core.failure.CheckoutRollbackReasonCategory
import com.kinetix.shop.core.failure.CheckoutRolledBackFailure
import com.kinetix.shop.core.failure.CheckoutTierRefusedFailure
import com.kinetix.shop.core.failure.CheckoutWaitingRoomFailure
import com.kinetix.shop.core.failure.ClientValidationFailure
import com.kinetix.shop.core.failure.ClientValidationReason
import com.kinetix.shop.core.failure.ConflictFailure
import com.kinetix.shop.core.failure.ForbiddenFailure
import com.kinetix.shop.core.failure.NetworkFailure
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.failure.RateLimitedFailure
import com.kinetix.shop.core.failure.ReviewAlreadySubmittedFailure
import com.kinetix.shop.core.failure.SignInDelayedFailure
import com.kinetix.shop.core.failure.StorageFailure
import com.kinetix.shop.core.failure.StorageFailureReason
import com.kinetix.shop.core.failure.TimeoutFailure
import com.kinetix.shop.core.failure.TopUpGatewayPendingFailure
import com.kinetix.shop.core.failure.TopUpGatewayRefusedFailure
import com.kinetix.shop.core.failure.TopUpLimitExceededFailure
import com.kinetix.shop.core.failure.TopUpNotCancellableFailure
import com.kinetix.shop.core.failure.UnauthorizedFailure
import com.kinetix.shop.core.failure.UnavailableFailure
import com.kinetix.shop.core.failure.UnknownOutcomeFailure
import com.kinetix.shop.core.failure.UnreadableAnswerFailure
import com.kinetix.shop.core.failure.ValidationFailure
import com.kinetix.shop.core.failure.WrongPasswordFailure
import com.kinetix.shop.core.failure.WrongTwoFactorCodeFailure
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Test

class FailureMessageMapperTest {
    @Test
    fun mapsEveryFailureTypeAndMachineCodeToExpectedResourceSpec() {
        assertEquals(
            FailureTextSpec(R.string.error_admin_not_supported),
            FailureMessageMapper.resolveSpec(AdminAccountNotSupportedFailure),
        )
        assertEquals(
            FailureTextSpec(R.string.error_challenge_expired),
            FailureMessageMapper.resolveSpec(ChallengeSpentFailure("CHALLENGE_SPENT")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wrong_totp_code),
            FailureMessageMapper.resolveSpec(WrongTwoFactorCodeFailure()),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wrong_password),
            FailureMessageMapper.resolveSpec(WrongPasswordFailure()),
        )
        assertEquals(
            FailureTextSpec(R.string.error_unauthorized),
            FailureMessageMapper.resolveSpec(UnauthorizedFailure("INVALID_CREDENTIALS")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_session_expired),
            FailureMessageMapper.resolveSpec(UnauthorizedFailure("SESSION_EXPIRED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_session_expired),
            FailureMessageMapper.resolveSpec(UnauthorizedFailure("SESSION_REFUSED_401")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_forbidden),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("FORBIDDEN")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_bot_challenge_required),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("BOT_CHALLENGE_REQUIRED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_bot_challenge_failed),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("BOT_CHALLENGE_FAILED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("HTTP_404")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_email_already_exists),
            FailureMessageMapper.resolveSpec(ConflictFailure("EMAIL_ALREADY_EXISTS")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_conflict),
            FailureMessageMapper.resolveSpec(ConflictFailure("CONFLICT")),
        )
        assertEquals(
            FailureTextSpec(
                resId = R.plurals.error_rate_limited,
                quantity = 12,
                formatArgs = persistentListOf(12),
            ),
            FailureMessageMapper.resolveSpec(RateLimitedFailure(12)),
        )
        assertEquals(
            FailureTextSpec(
                resId = R.plurals.error_rate_limited,
                quantity = 60,
                formatArgs = persistentListOf(60),
            ),
            FailureMessageMapper.resolveSpec(RateLimitedFailure(null)),
        )
        assertEquals(
            FailureTextSpec(
                resId = R.plurals.error_rate_limited,
                quantity = 5,
                formatArgs = persistentListOf(5),
            ),
            FailureMessageMapper.resolveSpec(SignInDelayedFailure(5)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_credentials_required),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.CREDENTIALS_REQUIRED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_password_too_short),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.PASSWORD_TOO_SHORT)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_invalid_totp_code),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.INVALID_TOTP_CODE)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_password_required),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.PASSWORD_REQUIRED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_profile_fields_required),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.PROFILE_FIELDS_REQUIRED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_search_malformed_query),
            FailureMessageMapper.resolveSpec(ValidationFailure("malformed_query")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_password_required),
            FailureMessageMapper.resolveSpec(ValidationFailure("PASSWORD_REQUIRED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_validation_generic),
            FailureMessageMapper.resolveSpec(ValidationFailure("HTTP_400")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_timeout),
            FailureMessageMapper.resolveSpec(TimeoutFailure),
        )
        assertEquals(
            FailureTextSpec(R.string.error_search_index_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("index_unavailable", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("GATEWAY_503", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_network),
            FailureMessageMapper.resolveSpec(NetworkFailure()),
        )
        assertEquals(
            FailureTextSpec(R.string.error_unreadable_response),
            FailureMessageMapper.resolveSpec(UnreadableAnswerFailure()),
        )
        assertEquals(
            FailureTextSpec(R.string.error_storage),
            FailureMessageMapper.resolveSpec(StorageFailure(StorageFailureReason.READ_FAILED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_search_corrupt_record),
            FailureMessageMapper.resolveSpec(UnknownOutcomeFailure("corrupt_record")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_unknown_outcome),
            FailureMessageMapper.resolveSpec(UnknownOutcomeFailure("GATEWAY_504")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_buyer_only),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("CUSTOMER_ROLE_REQUIRED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_topup_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("TOP_UP_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_key_reused),
            FailureMessageMapper.resolveSpec(ConflictFailure("IDEMPOTENCY_KEY_REUSED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_cannot_cancel),
            FailureMessageMapper.resolveSpec(ConflictFailure("TOP_UP_CANNOT_CANCEL")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_amount_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.TOP_UP_AMOUNT_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_bank_required),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_REQUIRED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_bank_not_allowed),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.TOP_UP_BANK_NOT_ALLOWED)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_ledger_unavailable),
            FailureMessageMapper.resolveSpec(StorageFailure(StorageFailureReason.LEDGER_UNAVAILABLE)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_ledger_corrupt_record),
            FailureMessageMapper.resolveSpec(StorageFailure(StorageFailureReason.CORRUPT_RECORD)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_amount_below_minimum),
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("TOP_UP_AMOUNT_BELOW_MINIMUM", null)),
        )
        assertEquals(
            R.string.error_wallet_amount_below_minimum_format,
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("TOP_UP_AMOUNT_BELOW_MINIMUM", "20000")).resId,
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_amount_above_limit),
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("TOP_UP_AMOUNT_ABOVE_LIMIT", null)),
        )
        assertEquals(
            R.string.error_wallet_amount_above_limit_format,
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("TOP_UP_AMOUNT_ABOVE_LIMIT", "2000000")).resId,
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_balance_limit_exceeded),
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("WALLET_BALANCE_LIMIT_EXCEEDED", null)),
        )
        assertEquals(
            R.string.error_wallet_balance_limit_exceeded_format,
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("WALLET_BALANCE_LIMIT_EXCEEDED", "2000000")).resId,
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_pending_limit_exceeded),
            FailureMessageMapper.resolveSpec(TopUpLimitExceededFailure("PENDING_TOP_UP_LIMIT_EXCEEDED", "1", "TOPUP-1")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_not_cancellable),
            FailureMessageMapper.resolveSpec(TopUpNotCancellableFailure("TOPUP-1", "SUCCESS")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_cancel_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("TOP_UP_CANCEL_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_gateway_refused),
            FailureMessageMapper.resolveSpec(TopUpGatewayRefusedFailure("TOPUP-1")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_wallet_gateway_pending),
            FailureMessageMapper.resolveSpec(TopUpGatewayPendingFailure("TOPUP-1")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_rolled_back_escrow),
            FailureMessageMapper.resolveSpec(
                CheckoutRolledBackFailure(
                    orderNumber = "ORD-1",
                    rolledBack = true,
                    replayed = false,
                    reasonCategory = CheckoutRollbackReasonCategory.ESCROW,
                )
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_rollback_pending),
            FailureMessageMapper.resolveSpec(
                CheckoutRolledBackFailure(
                    orderNumber = "ORD-1",
                    rolledBack = false,
                    replayed = true,
                    reasonCategory = CheckoutRollbackReasonCategory.GENERAL,
                )
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_key_reused),
            FailureMessageMapper.resolveSpec(CheckoutKeyReusedFailure("ORD-1")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_tier_not_established),
            FailureMessageMapper.resolveSpec(
                CheckoutTierRefusedFailure(
                    code = "SHIPPING_TIER_NOT_ESTABLISHED",
                    requestedTier = "KINETIX_INSTANT",
                    availableTiers = persistentListOf("KINETIX_REGULAR"),
                )
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_address_ambiguous),
            FailureMessageMapper.resolveSpec(CheckoutAddressNotPlacedFailure("AMBIGUOUS")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_waiting_room_queued),
            FailureMessageMapper.resolveSpec(CheckoutWaitingRoomFailure(3, 2, 10, 5)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_in_progress),
            FailureMessageMapper.resolveSpec(UnknownOutcomeFailure("CHECKOUT_IN_PROGRESS")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_checkout_attempt_pending),
            FailureMessageMapper.resolveSpec(ConflictFailure("CHECKOUT_ATTEMPT_PENDING")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_order_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("ORDER_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_orders_page_out_of_range),
            FailureMessageMapper.resolveSpec(ValidationFailure("PAGE_OUT_OF_RANGE")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_orders_page_size_out_of_range),
            FailureMessageMapper.resolveSpec(ValidationFailure("PAGE_SIZE_OUT_OF_RANGE")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_orders_status_unknown),
            FailureMessageMapper.resolveSpec(ValidationFailure("STATUS_UNKNOWN")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_already_submitted),
            FailureMessageMapper.resolveSpec(ReviewAlreadySubmittedFailure("rev-1")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_rating_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.REVIEW_RATING_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_comment_too_long),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.REVIEW_COMMENT_TOO_LONG)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_validation_failed),
            FailureMessageMapper.resolveSpec(ValidationFailure("VALIDATION_FAILED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_not_eligible),
            FailureMessageMapper.resolveSpec(ValidationFailure("UNPROCESSABLE_ENTITY")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_review_service_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("SERVICE_UNAVAILABLE", 17)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_epoch_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.NOTARY_EPOCH_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_order_reference_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.NOTARY_ORDER_REFERENCE_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_review_reference_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.NOTARY_REVIEW_REFERENCE_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_epoch_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("EPOCH_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_no_evidence),
            FailureMessageMapper.resolveSpec(NotFoundFailure("NO_EVIDENCE")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_epoch_not_final),
            FailureMessageMapper.resolveSpec(ConflictFailure("EPOCH_NOT_FINAL")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_epoch_abandoned),
            FailureMessageMapper.resolveSpec(ConflictFailure("EPOCH_ABANDONED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_signer_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("SIGNER_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_chain_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("CHAIN_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("NOTARY_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_notary_disagreement),
            FailureMessageMapper.resolveSpec(UnavailableFailure("NOTARY_DISAGREEMENT", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_device_token_invalid),
            FailureMessageMapper.resolveSpec(
                ClientValidationFailure(ClientValidationReason.NOTIFICATION_DEVICE_TOKEN_INVALID),
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_verification_failed),
            FailureMessageMapper.resolveSpec(
                ClientValidationFailure(ClientValidationReason.NOTIFICATION_NONCE_INVALID),
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_address_gone),
            FailureMessageMapper.resolveSpec(ValidationFailure("ADDRESS_GONE")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_verification_failed),
            FailureMessageMapper.resolveSpec(ValidationFailure("VERIFICATION_FAILED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_verification_not_pending),
            FailureMessageMapper.resolveSpec(ValidationFailure("VERIFICATION_NOT_PENDING")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_verification_already_pending),
            FailureMessageMapper.resolveSpec(
                RateLimitedFailure(retryAfterSeconds = 413, code = "VERIFICATION_ALREADY_PENDING"),
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_sender_rejected),
            FailureMessageMapper.resolveSpec(ConflictFailure("SENDER_REJECTED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("SENDER_UNAVAILABLE", 30)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("STORE_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_push_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("TOKEN_UNVERIFIABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_message_empty),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_EMPTY)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_message_too_long),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_TOO_LONG)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_message_invalid_chars),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.CHAT_MESSAGE_INVALID_CHARS)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_conversation_invalid),
            FailureMessageMapper.resolveSpec(ClientValidationFailure(ClientValidationReason.CHAT_CONVERSATION_INVALID)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_malformed_input),
            FailureMessageMapper.resolveSpec(ValidationFailure("CHAT_MALFORMED_INPUT")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_conversation_with_self),
            FailureMessageMapper.resolveSpec(ValidationFailure("CHAT_CONVERSATION_WITH_SELF")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_conversation_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("CHAT_CONVERSATION_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_unknown_principal),
            FailureMessageMapper.resolveSpec(NotFoundFailure("CHAT_UNKNOWN_PRINCIPAL")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_message_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("CHAT_MESSAGE_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_forbidden),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("CHAT_FORBIDDEN")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_chat_unavailable),
            FailureMessageMapper.resolveSpec(UnavailableFailure("CHAT_DEPENDENCY_UNAVAILABLE", null)),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_not_permitted),
            FailureMessageMapper.resolveSpec(ForbiddenFailure("CHAT_CALL_NOT_PERMITTED")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_not_found),
            FailureMessageMapper.resolveSpec(NotFoundFailure("VOICE_CALL_NOT_FOUND")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_callee_busy),
            FailureMessageMapper.resolveSpec(ConflictFailure("VOICE_CALL_CALLEE_BUSY")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_invalid_state),
            FailureMessageMapper.resolveSpec(ConflictFailure("VOICE_CALL_INVALID_STATE")),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_microphone_required),
            FailureMessageMapper.resolveSpec(
                ClientValidationFailure(ClientValidationReason.VOICE_CALL_MICROPHONE_REQUIRED),
            ),
        )
        assertEquals(
            FailureTextSpec(R.string.error_voice_call_media_failed),
            FailureMessageMapper.resolveSpec(UnavailableFailure("VOICE_CALL_SDP_FAILED", null)),
        )
    }
}
