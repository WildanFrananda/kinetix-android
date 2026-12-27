package com.kinetix.shop.repositories.order

import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.order.OrderPage

interface OrderRepository {
    suspend fun listMyOrders(
        status: OrderStatus? = null,
        page: Int = 1,
        pageSize: Int = NetworkPolicy.DEFAULT_ORDERS_PAGE_SIZE,
    ): Result<OrderPage>

    suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder>
}
