package com.kinetix.shop.models.wallet

enum class TopUpAdminFeeType {
    FLAT,
    PERCENTAGE_BPS_CEIL,
    UNKNOWN,
    ;

    companion object {
        fun fromWire(
            raw: String?,
        ): TopUpAdminFeeType {
            return when (raw?.trim()?.uppercase()) {
                "FLAT" -> FLAT
                "PERCENTAGE_BPS_CEIL" -> PERCENTAGE_BPS_CEIL
                else -> UNKNOWN
            }
        }
    }
}
