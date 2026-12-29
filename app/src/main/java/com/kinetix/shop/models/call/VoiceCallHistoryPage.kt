package com.kinetix.shop.models.call

import com.kinetix.shop.models.ids.CallId
import kotlinx.collections.immutable.ImmutableList

data class VoiceCallHistoryPage(
    val calls: ImmutableList<VoiceCallRecord>,
    val nextBefore: CallId?,
)
