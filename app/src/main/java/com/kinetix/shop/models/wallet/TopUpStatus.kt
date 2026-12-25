package com.kinetix.shop.models.wallet

enum class TopUpStatus {
    PENDING,
    SUCCESS,
    CANCELLED,
    FAILED,
    EXPIRED,
    NEEDS_ATTENTION,
    UNKNOWN,
    ;

    val shouldPoll: Boolean
        get() = this == PENDING

    val isTerminal: Boolean
        get() = this == SUCCESS ||
            this == CANCELLED ||
            this == FAILED ||
            this == EXPIRED ||
            this == NEEDS_ATTENTION

    companion object {
        fun fromWire(
            raw: String?,
        ): TopUpStatus {
            return when (raw?.trim()?.uppercase()) {
                "PENDING" -> PENDING
                "SUCCESS" -> SUCCESS
                "CANCELLED" -> CANCELLED
                "FAILED" -> FAILED
                "EXPIRED" -> EXPIRED
                "NEEDS_ATTENTION" -> NEEDS_ATTENTION
                else -> UNKNOWN
            }
        }
    }
}
