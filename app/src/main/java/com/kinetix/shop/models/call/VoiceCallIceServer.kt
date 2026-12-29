package com.kinetix.shop.models.call

import kotlinx.collections.immutable.ImmutableList

data class VoiceCallIceServer(
    val urls: ImmutableList<String>,
    val username: String,
    val credential: String,
)
