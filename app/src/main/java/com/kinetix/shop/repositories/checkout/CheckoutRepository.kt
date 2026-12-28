package com.kinetix.shop.repositories.checkout

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.checkout.CheckoutInput
import com.kinetix.shop.models.checkout.CheckoutQuote
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.checkout.ShippingServiceTier
import com.kinetix.shop.models.checkout.UnfinishedCheckoutAttempt
import com.kinetix.shop.models.checkout.WaitingRoomStatus
import com.kinetix.shop.models.ids.IdempotencyKey
import com.kinetix.shop.models.ids.OrderId

interface CheckoutRepository {
    suspend fun getUnfinishedCheckout(): Result<UnfinishedCheckoutAttempt?>

    suspend fun quoteCheckout(
        shippingAddress: String,
        shippingServiceTier: ShippingServiceTier? = null,
        voucherCode: String? = null,
    ): Result<CheckoutQuote>

    suspend fun placeOrder(
        input: CheckoutInput,
        turnstileToken: String? = null,
    ): Result<PlacedOrder>

    suspend fun retryUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
        turnstileToken: String? = null,
    ): Result<PlacedOrder>

    suspend fun discardUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel>

    suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder>

    suspend fun pollWaitingRoom(): Result<WaitingRoomStatus>
}
