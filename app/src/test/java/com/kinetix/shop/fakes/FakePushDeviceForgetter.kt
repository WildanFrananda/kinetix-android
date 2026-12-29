package com.kinetix.shop.fakes

import com.kinetix.shop.core.result.Ok
import com.kinetix.shop.core.result.Result
import com.kinetix.shop.core.result.UnitSentinel
import com.kinetix.shop.models.auth.StoredSession
import com.kinetix.shop.services.notification.PushDeviceForgetter

class FakePushDeviceForgetter : PushDeviceForgetter {
    val signOutSessions = mutableListOf<StoredSession>()
    val staleTokenRequests = mutableListOf<Pair<StoredSession, String>>()
    var onSignOutForget: (() -> Unit)? = null
    var staleTokenResult: Result<UnitSentinel> = Ok(UnitSentinel)

    override suspend fun forgetBeforeSignOut(
        session: StoredSession,
    ) {
        signOutSessions.add(session)
        onSignOutForget?.invoke()
    }

    override suspend fun forgetStaleToken(
        session: StoredSession,
        staleToken: String,
    ): Result<UnitSentinel> {
        staleTokenRequests.add(session to staleToken)
        return staleTokenResult
    }
}
