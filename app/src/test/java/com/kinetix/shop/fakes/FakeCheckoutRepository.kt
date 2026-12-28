package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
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
import com.kinetix.shop.repositories.checkout.CheckoutRepository

class FakeCheckoutRepository : CheckoutRepository {
    var getUnfinishedHandler: suspend () -> Result<UnfinishedCheckoutAttempt?> = { Ok(null) }
    var quoteCheckoutHandler: suspend (String, ShippingServiceTier?, String?) -> Result<CheckoutQuote> =
        { _, _, _ ->
            Err(NotFoundFailure("QUOTE_NOT_CONFIGURED"))
        }
    var placeOrderHandler: suspend (CheckoutInput, String?) -> Result<PlacedOrder> = { _, _ ->
        Err(NotFoundFailure("NOT_CONFIGURED"))
    }
    var retryUnfinishedHandler: suspend (IdempotencyKey, String?) -> Result<PlacedOrder> = { _, _ ->
        Err(NotFoundFailure("NOT_CONFIGURED"))
    }
    var discardUnfinishedHandler: suspend (IdempotencyKey) -> Result<UnitSentinel> = {
        Ok(UnitSentinel)
    }
    var getOrderHandler: suspend (OrderId) -> Result<PlacedOrder> = {
        Err(NotFoundFailure("ORDER_NOT_FOUND"))
    }
    var pollWaitingRoomHandler: suspend () -> Result<WaitingRoomStatus> = {
        Ok(
            WaitingRoomStatus(
                active = false,
                admitted = true,
                position = null,
                ahead = null,
                totalQueued = null,
                pollAfterSeconds = 5,
                expiresInSeconds = null,
            )
        )
    }

    val quoteCalls = mutableListOf<Triple<String, ShippingServiceTier?, String?>>()
    val placeOrderCalls = mutableListOf<Pair<CheckoutInput, String?>>()
    val retryCalls = mutableListOf<Pair<IdempotencyKey, String?>>()
    val discardCalls = mutableListOf<IdempotencyKey>()
    var waitingRoomPollCount: Int = 0

    override suspend fun getUnfinishedCheckout(): Result<UnfinishedCheckoutAttempt?> {
        return getUnfinishedHandler()
    }

    override suspend fun quoteCheckout(
        shippingAddress: String,
        shippingServiceTier: ShippingServiceTier?,
        voucherCode: String?,
    ): Result<CheckoutQuote> {
        quoteCalls.add(Triple(shippingAddress, shippingServiceTier, voucherCode))
        return quoteCheckoutHandler(shippingAddress, shippingServiceTier, voucherCode)
    }

    override suspend fun placeOrder(
        input: CheckoutInput,
        turnstileToken: String?,
    ): Result<PlacedOrder> {
        placeOrderCalls.add(input to turnstileToken)
        return placeOrderHandler(input, turnstileToken)
    }

    override suspend fun retryUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
        turnstileToken: String?,
    ): Result<PlacedOrder> {
        retryCalls.add(idempotencyKey to turnstileToken)
        return retryUnfinishedHandler(idempotencyKey, turnstileToken)
    }

    override suspend fun discardUnfinishedCheckout(
        idempotencyKey: IdempotencyKey,
    ): Result<UnitSentinel> {
        discardCalls.add(idempotencyKey)
        return discardUnfinishedHandler(idempotencyKey)
    }

    override suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder> {
        return getOrderHandler(orderId)
    }

    override suspend fun pollWaitingRoom(): Result<WaitingRoomStatus> {
        waitingRoomPollCount += 1
        return pollWaitingRoomHandler()
    }
}
