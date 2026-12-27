package com.kinetix.shop.fakes

import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.models.checkout.PlacedOrder
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.models.order.OrderPage
import com.kinetix.shop.repositories.order.OrderRepository

class FakeOrderRepository : OrderRepository {
    var listMyOrdersHandler: suspend (OrderStatus?, Int, Int) -> Result<OrderPage> = { _, _, _ ->
        Err(NotFoundFailure("NOT_CONFIGURED"))
    }
    var getOrderHandler: suspend (OrderId) -> Result<PlacedOrder> = {
        Err(NotFoundFailure("ORDER_NOT_FOUND"))
    }

    val listCalls = mutableListOf<Triple<OrderStatus?, Int, Int>>()
    val getOrderCalls = mutableListOf<OrderId>()

    override suspend fun listMyOrders(
        status: OrderStatus?,
        page: Int,
        pageSize: Int,
    ): Result<OrderPage> {
        listCalls.add(Triple(status, page, pageSize))
        return listMyOrdersHandler(status, page, pageSize)
    }

    override suspend fun getOrder(
        orderId: OrderId,
    ): Result<PlacedOrder> {
        getOrderCalls.add(orderId)
        return getOrderHandler(orderId)
    }
}
