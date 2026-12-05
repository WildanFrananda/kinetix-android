package com.kinetix.shop.core.network

import com.kinetix.shop.core.failure.Failure
import com.kinetix.shop.core.failure.ForbiddenFailure

object BotChallengeHelper {
    const val DEFAULT_CHALLENGE_PATH = "/api/v1/edge/turnstile/challenge"

    private val safePathPattern = Regex("""^/[A-Za-z0-9/_\-.]+$""")

    fun isBotChallengeFailure(failure: Failure): Boolean {
        if (failure !is ForbiddenFailure) {
            return false
        }
        return failure.code == "BOT_CHALLENGE_REQUIRED" || failure.code == "BOT_CHALLENGE_FAILED"
    }

    fun resolveChallengeUrl(
        baseUrl: String,
        challengePath: String? = null,
    ): String? {
        val cleanBase = baseUrl.trim().removeSuffix("/")
        if (!cleanBase.startsWith("https://")) {
            return null
        }
        val candidatePath = challengePath?.trim().orEmpty().ifEmpty { DEFAULT_CHALLENGE_PATH }
        if (candidatePath.startsWith("//") || candidatePath.contains("..") || !safePathPattern.matches(candidatePath)) {
            return null
        }
        return "$cleanBase$candidatePath"
    }
}
