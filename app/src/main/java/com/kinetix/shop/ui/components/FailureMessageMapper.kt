package com.kinetix.shop.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.kinetix.shop.R
import com.kinetix.shop.core.config.NetworkPolicy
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
import com.kinetix.shop.core.failure.Failure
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
import com.kinetix.shop.core.format.LocaleFormatter
import kotlinx.collections.immutable.persistentListOf

object FailureMessageMapper {
    fun resolveSpec(
        failure: Failure,
    ): FailureTextSpec {
        return when (failure) {
            is AdminAccountNotSupportedFailure -> FailureTextSpec(R.string.error_admin_not_supported)
            is ChallengeSpentFailure -> FailureTextSpec(R.string.error_challenge_expired)
            is WrongTwoFactorCodeFailure -> FailureTextSpec(R.string.error_wrong_totp_code)
            is WrongPasswordFailure -> FailureTextSpec(R.string.error_wrong_password)
            is UnauthorizedFailure -> {
                val resId = when (failure.code) {
                    "NOT_SIGNED_IN",
                    "NO_SESSION",
                    "NOT_AUTHENTICATED",
                    "SESSION_AMBIGUOUS_DROP",
                    "SESSION_EXPIRED",
                    "SESSION_ENDED",
                    "EXPIRED",
                    "PRINCIPAL_MISMATCH" -> R.string.error_session_expired

                    "SESSION_REQUIRED" -> R.string.error_tracking_session_required

                    else -> if (failure.code?.startsWith("SESSION_REFUSED_") == true) {
                        R.string.error_session_expired
                    } else {
                        R.string.error_unauthorized
                    }
                }
                FailureTextSpec(resId)
            }
            is ForbiddenFailure -> {
                val resId = when (failure.code) {
                    "BOT_CHALLENGE_REQUIRED" -> R.string.error_bot_challenge_required
                    "BOT_CHALLENGE_FAILED" -> R.string.error_bot_challenge_failed
                    "CUSTOMER_ROLE_REQUIRED" -> R.string.error_wallet_buyer_only
                    "CHAT_CALL_NOT_PERMITTED" -> R.string.error_voice_call_not_permitted
                    "CHAT_FORBIDDEN" -> R.string.error_chat_forbidden
                    else -> R.string.error_forbidden
                }
                FailureTextSpec(resId)
            }
            is NotFoundFailure -> {
                val resId = when (failure.code) {
                    "PRODUCT_NOT_IN_CATALOG" -> R.string.error_product_not_in_catalog
                    "TOP_UP_NOT_FOUND" -> R.string.error_wallet_topup_not_found
                    "CHECKOUT_NOT_FOUND" -> R.string.error_checkout_not_found
                    "ORDER_NOT_FOUND" -> R.string.error_order_not_found
                    "EPOCH_NOT_FOUND" -> R.string.error_notary_epoch_not_found
                    "NO_EVIDENCE" -> R.string.error_notary_no_evidence
                    "CHAT_CONVERSATION_NOT_FOUND" -> R.string.error_chat_conversation_not_found
                    "CHAT_UNKNOWN_PRINCIPAL" -> R.string.error_chat_unknown_principal
                    "CHAT_MESSAGE_NOT_FOUND" -> R.string.error_chat_message_not_found
                    "VOICE_CALL_NOT_FOUND" -> R.string.error_voice_call_not_found
                    else -> R.string.error_not_found
                }
                FailureTextSpec(resId)
            }
            is ConflictFailure -> {
                val resId = when (failure.code) {
                    "EMAIL_ALREADY_EXISTS" -> R.string.error_email_already_exists
                    "CART_BUSY" -> R.string.error_cart_busy
                    "IDEMPOTENCY_KEY_REUSED" -> R.string.error_wallet_key_reused
                    "TOP_UP_CANNOT_CANCEL" -> R.string.error_wallet_cannot_cancel
                    "MERCHANT_NOT_TRADING" -> R.string.error_checkout_merchant_not_trading
                    "CHECKOUT_ATTEMPT_PENDING" -> R.string.error_checkout_attempt_pending
                    "CHECKOUT_ALREADY_RESOLVED" -> R.string.error_checkout_already_resolved
                    "EPOCH_NOT_FINAL" -> R.string.error_notary_epoch_not_final
                    "EPOCH_ABANDONED" -> R.string.error_notary_epoch_abandoned
                    "SENDER_REJECTED" -> R.string.error_push_sender_rejected
                    "VOICE_CALL_CALLEE_BUSY" -> R.string.error_voice_call_callee_busy
                    "VOICE_CALL_INVALID_STATE" -> R.string.error_voice_call_invalid_state
                    else -> R.string.error_conflict
                }
                FailureTextSpec(resId)
            }
            is RateLimitedFailure -> {
                if (failure.code == "VERIFICATION_ALREADY_PENDING") {
                    FailureTextSpec(R.string.error_push_verification_already_pending)
                } else {
                    val waitSeconds = (failure.retryAfterSeconds ?: NetworkPolicy.DEFAULT_RETRY_AFTER_SECONDS)
                        .coerceAtLeast(1)
                    FailureTextSpec(
                        resId = R.plurals.error_rate_limited,
                        quantity = waitSeconds,
                        formatArgs = persistentListOf(waitSeconds),
                    )
                }
            }
            is ReviewAlreadySubmittedFailure -> FailureTextSpec(R.string.error_review_already_submitted)
            is SignInDelayedFailure -> {
                val waitSeconds = failure.retryAfterSeconds.coerceAtLeast(1)
                FailureTextSpec(
                    resId = R.plurals.error_rate_limited,
                    quantity = waitSeconds,
                    formatArgs = persistentListOf(waitSeconds),
                )
            }
            is ClientValidationFailure -> {
                val resId = when (failure.reason) {
                    ClientValidationReason.CREDENTIALS_REQUIRED -> R.string.error_credentials_required
                    ClientValidationReason.PASSWORD_TOO_SHORT -> R.string.error_password_too_short
                    ClientValidationReason.INVALID_TOTP_CODE -> R.string.error_invalid_totp_code
                    ClientValidationReason.PASSWORD_REQUIRED -> R.string.error_password_required
                    ClientValidationReason.PROFILE_FIELDS_REQUIRED -> R.string.error_profile_fields_required
                    ClientValidationReason.TOP_UP_AMOUNT_INVALID -> R.string.error_wallet_amount_invalid
                    ClientValidationReason.TOP_UP_BANK_REQUIRED -> R.string.error_wallet_bank_required
                    ClientValidationReason.TOP_UP_BANK_NOT_ALLOWED -> R.string.error_wallet_bank_not_allowed
                    ClientValidationReason.CHECKOUT_RECIPIENT_NAME_REQUIRED -> R.string.error_checkout_recipient_name_required
                    ClientValidationReason.CHECKOUT_RECIPIENT_PHONE_REQUIRED -> R.string.error_checkout_recipient_phone_required
                    ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_REQUIRED -> R.string.error_checkout_shipping_address_required
                    ClientValidationReason.CHECKOUT_RECIPIENT_NAME_TOO_LONG -> R.string.error_checkout_recipient_name_too_long
                    ClientValidationReason.CHECKOUT_RECIPIENT_PHONE_TOO_LONG -> R.string.error_checkout_recipient_phone_too_long
                    ClientValidationReason.CHECKOUT_SHIPPING_ADDRESS_TOO_LONG -> R.string.error_checkout_shipping_address_too_long
                    ClientValidationReason.CHECKOUT_VOUCHER_TOO_LONG -> R.string.error_checkout_voucher_too_long
                    ClientValidationReason.REVIEW_RATING_INVALID -> R.string.error_review_rating_invalid
                    ClientValidationReason.REVIEW_COMMENT_TOO_LONG -> R.string.error_review_comment_too_long
                    ClientValidationReason.REVIEW_ORDER_ID_INVALID -> R.string.error_review_order_id_invalid
                    ClientValidationReason.REVIEW_PRODUCT_SKU_REQUIRED -> R.string.error_review_product_required
                    ClientValidationReason.NOTARY_EPOCH_INVALID -> R.string.error_notary_epoch_invalid
                    ClientValidationReason.NOTARY_ORDER_REFERENCE_INVALID -> R.string.error_notary_order_reference_invalid
                    ClientValidationReason.NOTARY_REVIEW_REFERENCE_INVALID -> R.string.error_notary_review_reference_invalid
                    ClientValidationReason.NOTIFICATION_DEVICE_TOKEN_INVALID -> R.string.error_push_device_token_invalid
                    ClientValidationReason.NOTIFICATION_NONCE_INVALID -> R.string.error_push_verification_failed
                    ClientValidationReason.CHAT_MESSAGE_EMPTY -> R.string.error_chat_message_empty
                    ClientValidationReason.CHAT_MESSAGE_TOO_LONG -> R.string.error_chat_message_too_long
                    ClientValidationReason.CHAT_MESSAGE_INVALID_CHARS -> R.string.error_chat_message_invalid_chars
                    ClientValidationReason.CHAT_CONVERSATION_INVALID -> R.string.error_chat_conversation_invalid
                    ClientValidationReason.VOICE_CALL_INVALID_SDP -> R.string.error_voice_call_media_failed
                    ClientValidationReason.VOICE_CALL_INVALID_ICE -> R.string.error_voice_call_media_failed
                    ClientValidationReason.VOICE_CALL_MICROPHONE_REQUIRED -> R.string.error_voice_call_microphone_required
                    ClientValidationReason.VOICE_CALL_ORDER_REQUIRED -> R.string.error_voice_call_not_permitted
                }
                FailureTextSpec(resId)
            }
            is ValidationFailure -> {
                val resId = when (failure.code) {
                    "malformed_query" -> R.string.error_search_malformed_query
                    "PASSWORD_REQUIRED" -> R.string.error_password_required
                    "VOUCHER_CODE_REQUIRED" -> R.string.error_cart_voucher_required
                    "RECIPIENT_REQUIRED" -> when (failure.field) {
                        "recipientName" -> R.string.error_checkout_recipient_name_required
                        "recipientPhone" -> R.string.error_checkout_recipient_phone_required
                        "shippingAddress" -> R.string.error_checkout_shipping_address_required
                        else -> R.string.error_validation_generic
                    }
                    "FIELD_TOO_LONG" -> when (failure.field) {
                        "recipientName" -> R.string.error_checkout_recipient_name_too_long
                        "recipientPhone" -> R.string.error_checkout_recipient_phone_too_long
                        "shippingAddress" -> R.string.error_checkout_shipping_address_too_long
                        "voucherCode" -> R.string.error_checkout_voucher_too_long
                        else -> R.string.error_cart_voucher_too_long
                    }
                    "QUANTITY_OUT_OF_RANGE",
                    "CART_LINE_QUANTITY_OUT_OF_RANGE" -> R.string.error_cart_quantity_out_of_range
                    "PRODUCT_HAS_NO_USABLE_PRICE" -> R.string.error_cart_product_no_price
                    "PRODUCT_HAS_NO_MERCHANT" -> R.string.error_cart_product_no_merchant
                    "OWN_PRODUCT_NOT_PURCHASABLE" -> R.string.error_cart_own_product
                    "CART_EMPTY" -> R.string.error_checkout_cart_empty
                    "CART_SPANS_TWO_MERCHANTS" -> R.string.error_checkout_cart_two_merchants
                    "PRICING_REFUSED" -> R.string.error_checkout_pricing_refused
                    "ORDER_TOTAL_NOT_CHARGEABLE" -> R.string.error_checkout_total_zero
                    "PRODUCT_WEIGHT_UNKNOWN" -> R.string.error_checkout_weight_unknown
                    "MERCHANT_STORE_NOT_ON_MAP" -> R.string.error_checkout_store_not_on_map
                    "SHIPPING_NOT_SERVICEABLE" -> R.string.error_checkout_shipping_not_serviceable
                    "PAGE_OUT_OF_RANGE" -> R.string.error_orders_page_out_of_range
                    "PAGE_SIZE_OUT_OF_RANGE" -> R.string.error_orders_page_size_out_of_range
                    "STATUS_UNKNOWN" -> R.string.error_orders_status_unknown
                    "VALIDATION_FAILED" -> R.string.error_review_validation_failed
                    "UNPROCESSABLE_ENTITY" -> R.string.error_review_not_eligible
                    "INVALID_EPOCH" -> R.string.error_notary_epoch_invalid
                    "INVALID_REFERENCE" -> R.string.error_notary_order_reference_invalid
                    "INVALID_DEVICE_TOKEN",
                    "INVALID_PLATFORM",
                    "MALFORMED_BODY",
                    "BODY_TOO_LARGE" -> R.string.error_push_device_token_invalid
                    "ADDRESS_GONE" -> R.string.error_push_address_gone
                    "INVALID_NONCE",
                    "VERIFICATION_FAILED" -> R.string.error_push_verification_failed
                    "VERIFICATION_NOT_PENDING" -> R.string.error_push_verification_not_pending
                    "CHAT_MALFORMED_INPUT" -> R.string.error_chat_malformed_input
                    "CHAT_CONVERSATION_WITH_SELF" -> R.string.error_chat_conversation_with_self
                    else -> R.string.error_validation_generic
                }
                FailureTextSpec(resId)
            }
            is TimeoutFailure -> FailureTextSpec(R.string.error_timeout)
            is UnavailableFailure -> {
                val resId = when (failure.code) {
                    "index_unavailable",
                    "dependency_unavailable",
                    "stale" -> R.string.error_search_index_unavailable
                    "CATALOG_UNAVAILABLE" -> R.string.error_cart_catalog_unavailable
                    "CART_UNAVAILABLE" -> R.string.error_cart_unavailable
                    "BOT_CHALLENGE_UNAVAILABLE" -> R.string.error_bot_challenge_unavailable
                    "TOP_UP_CANCEL_UNAVAILABLE" -> R.string.error_wallet_cancel_unavailable
                    "SHIPPING_QUOTE_MALFORMED",
                    "SHIPPING_FEE_CONTRADICTED",
                    "ORDER_AMOUNTS_UNCHARGEABLE" -> R.string.error_checkout_shipping_quote_fault
                    "SHIPPING_UNAVAILABLE" -> R.string.error_checkout_shipping_unavailable
                    "PRICING_UNAVAILABLE" -> R.string.error_checkout_pricing_unavailable
                    "ADDRESS_LOOKUP_UNAVAILABLE" -> R.string.error_checkout_address_lookup_unavailable
                    "IDENTITY_UNAVAILABLE",
                    "IDENTITY_FAILED" -> R.string.error_checkout_identity_unavailable
                    "FEATURE_DISABLED" -> R.string.error_checkout_feature_disabled
                    "UPSTREAM_UNAVAILABLE",
                    "SOCKET_CLOSED",
                    "WEBSOCKET_REQUIRED" -> R.string.error_tracking_unavailable
                    "SERVICE_UNAVAILABLE" -> R.string.error_review_service_unavailable
                    "SIGNER_UNAVAILABLE" -> R.string.error_notary_signer_unavailable
                    "CHAIN_UNAVAILABLE" -> R.string.error_notary_chain_unavailable
                    "NOTARY_UNAVAILABLE",
                    "NOTARY_INTERNAL" -> R.string.error_notary_unavailable
                    "NOTARY_DISAGREEMENT" -> R.string.error_notary_disagreement
                    "SENDER_UNAVAILABLE",
                    "STORE_UNAVAILABLE",
                    "TOKEN_UNVERIFIABLE" -> R.string.error_push_unavailable
                    "CHAT_DEPENDENCY_UNAVAILABLE",
                    "CHAT_CORRUPT_RECORD",
                    "CHAT_COMMAND_REFUSED",
                    "CHAT_BROKER_UNCONFIGURED" -> R.string.error_chat_unavailable
                    "VOICE_CALL_MEDIA_INIT_FAILED",
                    "VOICE_CALL_SDP_FAILED" -> R.string.error_voice_call_media_failed
                    else -> R.string.error_unavailable
                }
                FailureTextSpec(resId)
            }
            is NetworkFailure -> FailureTextSpec(R.string.error_network)
            is UnreadableAnswerFailure -> FailureTextSpec(R.string.error_unreadable_response)
            is StorageFailure -> {
                val resId = when (failure.reason) {
                    StorageFailureReason.LEDGER_UNAVAILABLE -> R.string.error_ledger_unavailable
                    StorageFailureReason.CORRUPT_RECORD -> R.string.error_ledger_corrupt_record
                    else -> R.string.error_storage
                }
                FailureTextSpec(resId)
            }
            is TopUpLimitExceededFailure -> {
                val formattedLimit = failure.limitAmount?.takeIf { it.isNotBlank() }?.let { raw ->
                    LocaleFormatter.formatMoney(
                        amountString = raw,
                        currencyCode = "IDR",
                    )
                }
                when (failure.code) {
                    "TOP_UP_AMOUNT_BELOW_MINIMUM" -> if (formattedLimit != null) {
                        FailureTextSpec(
                            resId = R.string.error_wallet_amount_below_minimum_format,
                            formatArgs = persistentListOf(formattedLimit),
                        )
                    } else {
                        FailureTextSpec(R.string.error_wallet_amount_below_minimum)
                    }

                    "TOP_UP_AMOUNT_ABOVE_LIMIT" -> if (formattedLimit != null) {
                        FailureTextSpec(
                            resId = R.string.error_wallet_amount_above_limit_format,
                            formatArgs = persistentListOf(formattedLimit),
                        )
                    } else {
                        FailureTextSpec(R.string.error_wallet_amount_above_limit)
                    }

                    "WALLET_BALANCE_LIMIT_EXCEEDED" -> if (formattedLimit != null) {
                        FailureTextSpec(
                            resId = R.string.error_wallet_balance_limit_exceeded_format,
                            formatArgs = persistentListOf(formattedLimit),
                        )
                    } else {
                        FailureTextSpec(R.string.error_wallet_balance_limit_exceeded)
                    }

                    "PENDING_TOP_UP_LIMIT_EXCEEDED" -> FailureTextSpec(R.string.error_wallet_pending_limit_exceeded)

                    else -> FailureTextSpec(R.string.error_validation_generic)
                }
            }
            is TopUpNotCancellableFailure -> FailureTextSpec(R.string.error_wallet_not_cancellable)
            is TopUpGatewayRefusedFailure -> FailureTextSpec(R.string.error_wallet_gateway_refused)
            is TopUpGatewayPendingFailure -> FailureTextSpec(R.string.error_wallet_gateway_pending)
            is CheckoutRolledBackFailure -> {
                val resId = if (!failure.rolledBack) {
                    R.string.error_checkout_rollback_pending
                } else {
                    when (failure.reasonCategory) {
                        CheckoutRollbackReasonCategory.VOUCHER -> R.string.error_checkout_rolled_back_voucher
                        CheckoutRollbackReasonCategory.FLASH_SALE -> R.string.error_checkout_rolled_back_flash_sale
                        CheckoutRollbackReasonCategory.STOCK -> R.string.error_checkout_rolled_back_stock
                        CheckoutRollbackReasonCategory.ESCROW -> R.string.error_checkout_rolled_back_escrow
                        CheckoutRollbackReasonCategory.FULFILMENT -> R.string.error_checkout_rolled_back_fulfilment
                        CheckoutRollbackReasonCategory.DEPENDENCY_UNAVAILABLE -> {
                            R.string.error_checkout_rolled_back_dependency
                        }
                        CheckoutRollbackReasonCategory.GENERAL -> R.string.error_checkout_rolled_back_general
                    }
                }
                FailureTextSpec(resId)
            }
            is CheckoutKeyReusedFailure -> FailureTextSpec(R.string.error_checkout_key_reused)
            is CheckoutTierRefusedFailure -> {
                val resId = if (failure.code == "SHIPPING_TIER_UNKNOWN") {
                    R.string.error_checkout_tier_unknown
                } else {
                    R.string.error_checkout_tier_not_established
                }
                FailureTextSpec(resId)
            }
            is CheckoutAddressNotPlacedFailure -> {
                val resId = when (failure.reasonCode) {
                    "NOT_FOUND" -> R.string.error_checkout_address_not_found
                    "AMBIGUOUS" -> R.string.error_checkout_address_ambiguous
                    "OUT_OF_SERVICE_AREA" -> R.string.error_checkout_address_out_of_area
                    "INSUFFICIENT_ADDRESS" -> R.string.error_checkout_address_insufficient
                    "TOO_VAGUE" -> R.string.error_checkout_address_too_vague
                    else -> R.string.error_checkout_address_not_placed_generic
                }
                FailureTextSpec(resId)
            }
            is CheckoutWaitingRoomFailure -> FailureTextSpec(R.string.error_checkout_waiting_room_queued)
            is UnknownOutcomeFailure -> {
                val resId = when (failure.code) {
                    "corrupt_record" -> R.string.error_search_corrupt_record
                    "CART_UNAVAILABLE" -> R.string.error_cart_write_unknown
                    "CHECKOUT_IN_PROGRESS",
                    "IDEMPOTENCY_IN_PROGRESS" -> R.string.error_checkout_in_progress
                    "DATABASE_UNAVAILABLE" -> R.string.error_checkout_database_unavailable
                    "API_UNAVAILABLE" -> R.string.error_checkout_api_unavailable
                    else -> R.string.error_unknown_outcome
                }
                FailureTextSpec(resId)
            }
        }
    }

    @Composable
    fun resolve(
        failure: Failure,
    ): String {
        val spec = resolveSpec(failure)
        val args = spec.formatArgs.toTypedArray()
        return if (spec.quantity != null) {
            pluralStringResource(spec.resId, spec.quantity, *args)
        } else {
            stringResource(spec.resId, *args)
        }
    }
}
