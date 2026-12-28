package com.kinetix.shop.services.remote

import com.kinetix.shop.dto.cart.AddCartItemRequestDto
import com.kinetix.shop.dto.cart.ApplyCartVoucherRequestDto
import com.kinetix.shop.dto.cart.CartResponseDto
import com.kinetix.shop.dto.cart.UpdateCartItemRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteRequestDto
import com.kinetix.shop.dto.checkout.CheckoutQuoteResponseDto
import com.kinetix.shop.dto.checkout.OrderResponseDto
import com.kinetix.shop.dto.checkout.WaitingRoomStatusDto
import com.kinetix.shop.dto.order.OrderPageResponseDto
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface OrderApiService {
    @GET("api/v1/cart")
    suspend fun getCart(
        @Header("Authorization") bearerToken: String,
    ): Response<CartResponseDto>

    @POST("api/v1/cart/items")
    suspend fun addCartItem(
        @Header("Authorization") bearerToken: String,
        @Body request: AddCartItemRequestDto,
    ): Response<CartResponseDto>

    @PUT("api/v1/cart/items/{productId}")
    suspend fun updateCartItem(
        @Header("Authorization") bearerToken: String,
        @Path("productId") productId: String,
        @Body request: UpdateCartItemRequestDto,
    ): Response<CartResponseDto>

    @DELETE("api/v1/cart/items/{productId}")
    suspend fun removeCartItem(
        @Header("Authorization") bearerToken: String,
        @Path("productId") productId: String,
    ): Response<CartResponseDto>

    @POST("api/v1/cart/voucher")
    suspend fun applyCartVoucher(
        @Header("Authorization") bearerToken: String,
        @Body request: ApplyCartVoucherRequestDto,
    ): Response<CartResponseDto>

    @DELETE("api/v1/cart/voucher")
    suspend fun removeCartVoucher(
        @Header("Authorization") bearerToken: String,
    ): Response<CartResponseDto>

    @DELETE("api/v1/cart")
    suspend fun clearCart(
        @Header("Authorization") bearerToken: String,
    ): Response<Unit>

    @POST("api/v1/orders/quote")
    suspend fun quoteCheckout(
        @Header("Authorization") bearerToken: String,
        @Body request: CheckoutQuoteRequestDto,
    ): Response<CheckoutQuoteResponseDto>

    @POST("api/v1/orders/checkout")
    suspend fun checkout(
        @Header("Authorization") bearerToken: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Turnstile-Token") turnstileToken: String? = null,
        @Body requestBody: RequestBody,
    ): Response<OrderResponseDto>

    @GET("api/v1/orders/my-orders")
    suspend fun listMyOrders(
        @Header("Authorization") bearerToken: String,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 10,
    ): Response<OrderPageResponseDto>

    @GET("api/v1/orders/{orderId}")
    suspend fun getOrder(
        @Header("Authorization") bearerToken: String,
        @Path("orderId") orderId: String,
    ): Response<OrderResponseDto>

    @GET("api/v1/edge/waiting-room")
    suspend fun getWaitingRoomStatus(
        @Header("Authorization") bearerToken: String,
    ): Response<WaitingRoomStatusDto>
}
