package com.kinetix.shop.models.transaction

enum class PendingTransactionState {
    SUBMITTING,
    UNKNOWN_OUTCOME,
    AWAITING_SETTLEMENT,
    CONCLUDED,
}
