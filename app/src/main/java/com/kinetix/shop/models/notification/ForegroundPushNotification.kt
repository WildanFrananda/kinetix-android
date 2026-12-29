package com.kinetix.shop.models.notification

import androidx.compose.runtime.Immutable

@Immutable
data class ForegroundPushNotification(
    val title: String,
    val body: String,
    val orderId: String? = null,
    val orderNumber: String? = null,
    val awbNumber: String? = null,
    val returnNumber: String? = null,
    val template: String? = null,
)
