package com.kinetix.shop.services.notification

import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.auth.StoredSession

interface PushDeviceForgetter {
    suspend fun forgetBeforeSignOut(
        session: StoredSession,
    )

    suspend fun forgetStaleToken(
        session: StoredSession,
        staleToken: String,
    ): Result<UnitSentinel>
}
