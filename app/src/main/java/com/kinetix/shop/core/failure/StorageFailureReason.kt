package com.kinetix.shop.core.failure

enum class StorageFailureReason {
    READ_FAILED,
    WRITE_FAILED,
    CLEAR_FAILED,
    DIRECTORY_CREATION_FAILED,
    LEDGER_UNAVAILABLE,
    CORRUPT_RECORD,
}
