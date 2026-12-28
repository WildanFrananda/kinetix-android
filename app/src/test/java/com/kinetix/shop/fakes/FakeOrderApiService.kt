package com.kinetix.shop.fakes

import com.kinetix.shop.dto.cart.AddCartItemRequestDto
import com.kinetix.shop.dto.cart.ApplyCartVoucherRequestDto
import com.kinetix.shop.dto.cart.CartResponseDto
import com.kinetix.shop.dto.cart.UpdateCartItemRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteResponseDto
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.dto.checkout.WaitingRoomStatusDto
import com.kinetix.shop.dto.order.OrderPageResponseDto
import com.kinetix.shop.services.remote.OrderApiService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

class FakeOrderApiService : OrderApiService {
    var getCartHandler: suspend (String) -> Response<CartResponseDto> = {
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var addCartItemHandler: suspend (String, AddCartItemRequestDto) -> Response<CartResponseDto> = { _, _ ->
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var updateCartItemHandler: suspend (String, String, UpdateCartItemRequestDto) -> Response<CartResponseDto> =
        { _, _, _ ->
            Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
        }
    var removeCartItemHandler: suspend (String, String) -> Response<CartResponseDto> = { _, _ ->
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var applyCartVoucherHandler: suspend (String, ApplyCartVoucherRequestDto) -> Response<CartResponseDto> = { _, _ ->
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var removeCartVoucherHandler: suspend (String) -> Response<CartResponseDto> = {
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var clearCartHandler: suspend (String) -> Response<Unit> = {
        Response.success(204, Unit)
    }
    var quoteCheckoutHandler: suspend (String, CheckoutQuoteRequestDto) -> Response<CheckoutQuoteResponseDto> =
        { _, _ ->
            Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
        }
    var checkoutHandler: suspend (String, String, String?, RequestBody) -> Response<OrderResponseDto> =
        { _, _, _, _ ->
            Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
        }
    var listMyOrdersHandler: suspend (String, String?, Int, Int) -> Response<OrderPageResponseDto> =
        { _, _, _, _ ->
            Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
        }
    var getOrderHandler: suspend (String, String) -> Response<OrderResponseDto> = { _, _ ->
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }
    var getWaitingRoomStatusHandler: suspend (String) -> Response<WaitingRoomStatusDto> = {
        Response.error(500, "not configured".toResponseBody("text/plain".toMediaType()))
    }

    override suspend fun getCart(
        bearerToken: String,
    ): Response<CartResponseDto> {
        return getCartHandler(bearerToken)
    }

    override suspend fun addCartItem(
        bearerToken: String,
        request: AddCartItemRequestDto,
    ): Response<CartResponseDto> {
        return addCartItemHandler(bearerToken, request)
    }

    override suspend fun updateCartItem(
        bearerToken: String,
        productId: String,
        request: UpdateCartItemRequestDto,
    ): Response<CartResponseDto> {
        return updateCartItemHandler(bearerToken, productId, request)
    }

    override suspend fun removeCartItem(
        bearerToken: String,
        productId: String,
    ): Response<CartResponseDto> {
        return removeCartItemHandler(bearerToken, productId)
    }

    override suspend fun applyCartVoucher(
        bearerToken: String,
        request: ApplyCartVoucherRequestDto,
    ): Response<CartResponseDto> {
        return applyCartVoucherHandler(bearerToken, request)
    }

    override suspend fun removeCartVoucher(
        bearerToken: String,
    ): Response<CartResponseDto> {
        return removeCartVoucherHandler(bearerToken)
    }

    override suspend fun clearCart(
        bearerToken: String,
    ): Response<Unit> {
        return clearCartHandler(bearerToken)
    }

    override suspend fun quoteCheckout(
        bearerToken: String,
        request: CheckoutQuoteRequestDto,
    ): Response<CheckoutQuoteResponseDto> {
        return quoteCheckoutHandler(bearerToken, request)
    }

    override suspend fun checkout(
        bearerToken: String,
        idempotencyKey: String,
        turnstileToken: String?,
        requestBody: RequestBody,
    ): Response<OrderResponseDto> {
        return checkoutHandler(bearerToken, idempotencyKey, turnstileToken, requestBody)
    }

    override suspend fun listMyOrders(
        bearerToken: String,
        status: String?,
        page: Int,
        pageSize: Int,
    ): Response<OrderPageResponseDto> {
        return listMyOrdersHandler(bearerToken, status, page, pageSize)
    }

    override suspend fun getOrder(
        bearerToken: String,
        orderId: String,
    ): Response<OrderResponseDto> {
        return getOrderHandler(bearerToken, orderId)
    }

    override suspend fun getWaitingRoomStatus(
        bearerToken: String,
    ): Response<WaitingRoomStatusDto> {
        return getWaitingRoomStatusHandler(bearerToken)
    }
}
