package com.kinetix.shop.viewmodels.order

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetix.shop.core.failure.NotFoundFailure
import com.kinetix.shop.core.result.Err
import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.models.ids.OrderId
import com.kinetix.shop.repositories.order.OrderRepository
import com.kinetix.shop.state.order.OrderDetailErrorUiState
import com.kinetix.shop.state.order.OrderDetailLoadedUiState
import com.kinetix.shop.state.order.OrderDetailLoadingUiState
import com.kinetix.shop.state.order.OrderDetailUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OrderDetailViewModel @Inject constructor(
    private val orderRepository: OrderRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val mutableState = MutableStateFlow<OrderDetailUiState>(OrderDetailLoadingUiState)
    val uiState: StateFlow<OrderDetailUiState> = mutableState.asStateFlow()

    private val activeOrderId: OrderId? = savedStateHandle
        .get<String>("orderId")
        ?.takeIf { it.isNotBlank() }
        ?.let { OrderId(it) }

    private var loadJob: Job? = null
    private var stateGeneration: Long = 0L

    init {
        if (activeOrderId == null) {
            mutableState.value = OrderDetailErrorUiState(
                failure = NotFoundFailure(code = "ORDER_NOT_FOUND"),
            )
        } else {
            startLoad(
                orderId = activeOrderId,
                showSkeleton = true,
            )
        }
    }

    fun refresh() {
        val targetId = activeOrderId ?: return
        val showSkeleton = mutableState.value !is OrderDetailLoadedUiState
        startLoad(
            orderId = targetId,
            showSkeleton = showSkeleton,
        )
    }

    private fun startLoad(
        orderId: OrderId,
        showSkeleton: Boolean,
    ) {
        loadJob?.cancel()
        val generation = ++stateGeneration
        val existingLoaded = mutableState.value as? OrderDetailLoadedUiState
        if (showSkeleton || existingLoaded == null) {
            mutableState.value = OrderDetailLoadingUiState
        } else {
            mutableState.value = existingLoaded.copy(
                isRefreshing = true,
                actionFailure = null,
            )
        }

        loadJob = viewModelScope.launch {
            val result = orderRepository.getOrder(orderId)
            if (generation != stateGeneration) {
                return@launch
            }

            when (result) {
                is Ok -> {
                    mutableState.value = OrderDetailLoadedUiState(
                        order = result.value,
                        isRefreshing = false,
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
                        mutableState.value = OrderDetailErrorUiState(
                            failure = result.failure,
                        )
                    }
                }
            }
        }
    }
}
