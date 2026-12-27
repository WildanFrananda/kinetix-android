package com.kinetix.shop.core.failure

enum class CheckoutRollbackReasonCategory {
    VOUCHER,
    FLASH_SALE,
    STOCK,
    ESCROW,
    FULFILMENT,
    DEPENDENCY_UNAVAILABLE,
    GENERAL,
}
