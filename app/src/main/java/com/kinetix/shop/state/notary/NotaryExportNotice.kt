package com.kinetix.shop.state.notary

import androidx.compose.runtime.Immutable
import com.kinetix.shop.core.failure.Failure

@Immutable
data class NotaryExportNotice(
    val kind: NotaryExportNoticeKind,
    val byteCount: Int = 0,
    val failure: Failure? = null,
)
