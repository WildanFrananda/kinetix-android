package com.kinetix.shop.state.chat

import com.kinetix.shop.core.failure.Failure

data class ChatThreadErrorUiState(
    val failure: Failure,
) : ChatThreadUiState
