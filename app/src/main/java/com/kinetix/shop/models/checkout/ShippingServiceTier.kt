package com.kinetix.shop.models.checkout

enum class ShippingServiceTier(
    val wireName: String,
) {
    KINETIX_REGULAR("KINETIX_REGULAR"),
    KINETIX_SAMEDAY("KINETIX_SAMEDAY"),
    KINETIX_INSTANT("KINETIX_INSTANT"),
    KINETIX_CARGO("KINETIX_CARGO");

    companion object {
        fun fromWire(
            raw: String?,
        ): ShippingServiceTier? {
            val normalized = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.wireName == normalized }
        }
    }
}
