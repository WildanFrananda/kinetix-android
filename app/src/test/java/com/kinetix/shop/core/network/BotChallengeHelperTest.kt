package com.kinetix.shop.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BotChallengeHelperTest {
    @Test
    fun resolvesDefaultAndRelativeChallengePathsAgainstHttpsBase() {
        assertEquals(
            "https://api.wildanfrananda.my.id/api/v1/edge/turnstile/challenge",
            BotChallengeHelper.resolveChallengeUrl("https://api.wildanfrananda.my.id/", null),
        )
        assertEquals(
            "https://api.wildanfrananda.my.id/api/v1/edge/turnstile/challenge",
            BotChallengeHelper.resolveChallengeUrl(
                "https://api.wildanfrananda.my.id",
                "/api/v1/edge/turnstile/challenge",
            ),
        )
    }

    @Test
    fun rejectsUnsafeOrCrossOriginChallengePaths() {
        assertNull(BotChallengeHelper.resolveChallengeUrl("http://api.wildanfrananda.my.id", null))
        assertNull(
            BotChallengeHelper.resolveChallengeUrl(
                "https://api.wildanfrananda.my.id",
                "https://evil.example/challenge",
            )
        )
        assertNull(
            BotChallengeHelper.resolveChallengeUrl(
                "https://api.wildanfrananda.my.id",
                "//evil.example/challenge",
            )
        )
        assertNull(
            BotChallengeHelper.resolveChallengeUrl(
                "https://api.wildanfrananda.my.id",
                "/api/v1/../evil",
            )
        )
    }
}
