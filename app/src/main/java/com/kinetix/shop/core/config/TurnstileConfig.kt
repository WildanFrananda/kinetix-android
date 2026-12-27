package com.kinetix.shop.core.config

data class TurnstileConfig(
    val baseUrl: String = "",
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()
}
