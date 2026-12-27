package com.kinetix.shop.core.config

object NetworkPolicy {
    const val CONNECT_TIMEOUT_SECONDS = 10L
    const val READ_TIMEOUT_SECONDS = 15L
    const val WRITE_TIMEOUT_SECONDS = 15L
    const val CALL_TIMEOUT_SECONDS = 20L
    const val LOGOUT_TIMEOUT_MILLIS = 5_000L
    const val PROACTIVE_REFRESH_MARGIN_SECONDS = 60L
    const val DEFAULT_RETRY_AFTER_SECONDS = 60
    const val DEFAULT_PAGE_SIZE = 20
    const val DEFAULT_ORDERS_PAGE_SIZE = 10
    const val MAX_ORDERS_PAGE = 10_000
    const val MAX_PAGE_SIZE = 100
    const val DEFAULT_SUGGESTION_LIMIT = 5
    const val SEARCH_DEBOUNCE_MILLIS = 200L
    const val MIN_PASSWORD_LENGTH = 12
    const val TOTP_CODE_LENGTH = 6
    const val ONE_SECOND_MILLIS = 1_000L
    const val TOP_UP_POLL_INTERVAL_MILLIS = 8_000L
    const val DEFAULT_WAITING_ROOM_POLL_SECONDS = 5
    const val MAX_SHIPPING_ADDRESS_LENGTH = 500
    const val MAX_RECIPIENT_NAME_LENGTH = 128
    const val MAX_RECIPIENT_PHONE_LENGTH = 32
    const val MAX_VOUCHER_CODE_LENGTH = 50
}
