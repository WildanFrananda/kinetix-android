package com.kinetix.shop.state.tracking

import com.kinetix.shop.core.failure.Failure

data class LiveTrackingErrorUiState(
    val failure: Failure,
) : LiveTrackingUiState
