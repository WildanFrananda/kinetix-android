package com.kinetix.shop.models.wallet

enum class TopUpPaymentMethod(
    val wireName: String,
) {
    MIDTRANS_VA("MIDTRANS_VA"),
    MIDTRANS_QRIS("MIDTRANS_QRIS"),
    UNKNOWN("UNKNOWN"),
    ;

    companion object {
        fun fromWire(
            raw: String?,
        ): TopUpPaymentMethod {
            return when (raw?.trim()?.uppercase()) {
                "MIDTRANS_VA" -> MIDTRANS_VA
                "MIDTRANS_QRIS" -> MIDTRANS_QRIS
                else -> UNKNOWN
            }
        }
    }
}
