package com.kinetix.shop.viewmodels.order

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.config.NetworkPolicy
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.checkout.OrderStatus
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.state.order.OrdersErrorUiState
import com.kinetix.shop.state.order.OrdersLoadedUiState
import com.kinetix.shop.state.order.OrdersLoadingUiState
import com.kinetix.shop.state.order.OrdersUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OrdersViewModel @Inject constructor(
    private val orderRepository: OrderRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow<OrdersUiState>(OrdersLoadingUiState)
    val uiState: StateFlow<OrdersUiState> = mutableState.asStateFlow()

    private var selectedStatus: OrderStatus? = null
    private var loadJob: Job? = null
    private var paginateJob: Job? = null
    private var stateGeneration: Long = 0L

    init {
        loadFirstPage(
            status = null,
            showSkeleton = true,
        )
    }

    fun selectStatus(
        status: OrderStatus?,
    ) {
        if (status == selectedStatus && mutableState.value is OrdersLoadedUiState) {
            return
        }
        selectedStatus = status
        loadFirstPage(
            status = status,
            showSkeleton = true,
        )
    }

    fun refresh() {
        val showSkeleton = mutableState.value !is OrdersLoadedUiState
        loadFirstPage(
            status = selectedStatus,
            showSkeleton = showSkeleton,
        )
    }

    fun loadNextPage() {
        val current = mutableState.value as? OrdersLoadedUiState ?: return
        if (current.isLoadingMore || current.isRefreshing || !current.hasMore) {
            return
        }
        if (current.currentPage >= NetworkPolicy.MAX_ORDERS_PAGE) {
            return
        }
        if (paginateJob?.isActive == true) {
            return
        }

        val generation = stateGeneration
        val nextPage = current.currentPage + 1
        mutableState.value = current.copy(
            isLoadingMore = true,
            actionFailure = null,
        )

        paginateJob = viewModelScope.launch {
            val result = orderRepository.listMyOrders(
                status = current.selectedStatus,
                page = nextPage,
                pageSize = current.pageSize,
            )
            if (generation != stateGeneration) {
                return@launch
            }
            val latest = mutableState.value as? OrdersLoadedUiState ?: return@launch

            when (result) {
                is Ok -> {
                    val page = result.value
                    val seenIds = latest.orders.map { it.id }.toHashSet()
                    val dedupedNewItems = page.items.filter { seenIds.add(it.id) }
                    mutableState.value = latest.copy(
                        orders = (latest.orders + dedupedNewItems).toImmutableList(),
                        currentPage = page.page,
                        pageSize = page.pageSize,
                        totalCount = page.totalCount,
                        hasMore = page.hasNextPage,
                        isLoadingMore = false,
                        actionFailure = null,
                    )
                }

                is Err -> {
                    mutableState.value = latest.copy(
                        isLoadingMore = false,
                        actionFailure = result.failure,
                    )
                }
            }
        }
    }

    private fun loadFirstPage(
        status: OrderStatus?,
        showSkeleton: Boolean,
    ) {
        loadJob?.cancel()
        paginateJob?.cancel()
        paginateJob = null
        val generation = ++stateGeneration
        val existingLoaded = mutableState.value as? OrdersLoadedUiState
        if (showSkeleton || existingLoaded == null) {
            mutableState.value = OrdersLoadingUiState
        } else {
            mutableState.value = existingLoaded.copy(
                isRefreshing = true,
                isLoadingMore = false,
                actionFailure = null,
            )
        }

        loadJob = viewModelScope.launch {
            val result = orderRepository.listMyOrders(
                status = status,
                page = 1,
                pageSize = NetworkPolicy.DEFAULT_ORDERS_PAGE_SIZE,
            )
            if (generation != stateGeneration) {
                return@launch
            }

            when (result) {
                is Ok -> {
                    val page = result.value
                    val seenIds = HashSet<com.kinetix.shop.models.ids.OrderId>(page.items.size)
                    val uniqueItems = page.items.filter { seenIds.add(it.id) }
                    mutableState.value = OrdersLoadedUiState(
                        orders = uniqueItems.toImmutableList(),
                        selectedStatus = status,
                        currentPage = page.page,
                        pageSize = page.pageSize,
                        totalCount = page.totalCount,
                        hasMore = page.hasNextPage,
                        isRefreshing = false,
                        isLoadingMore = false,
                        actionFailure = null,
                    )
                }

                is Err -> {
                    if (existingLoaded != null && !showSkeleton) {
                        mutableState.value = existingLoaded.copy(
                            isRefreshing = false,
                            actionFailure = result.failure,
                        )
                    } else {
                        mutableState.value = OrdersErrorUiState(
                            failure = result.failure,
                            selectedStatus = status,
                        )
                    }
                }
            }
        }
    }
}
