package com.kinetix.shop.services.realtime

import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemJitterSource @Inject constructor() : JitterSource {
    private val random = SecureRandom()

    override fun nextFraction(): Double {
        return random.nextDouble()
    }
}
