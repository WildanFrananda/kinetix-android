package com.kinetix.shop.models.wallet

enum class VirtualAccountBank(
    val wireName: String,
) {
    BCA("BCA"),
    BNI("BNI"),
    BRI("BRI"),
    CIMB("CIMB"),
    PERMATA("PERMATA"),
    ;

    companion object {
        fun fromWire(
            raw: String?,
        ): VirtualAccountBank? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.wireName == normalized }
        }
    }
}
