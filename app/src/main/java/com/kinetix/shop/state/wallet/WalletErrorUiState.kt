package com.kinetix.shop.state.wallet

import com.kinetix.shop.core.failure.Failure

data class WalletErrorUiState(
    val failure: Failure,
) : WalletUiState
