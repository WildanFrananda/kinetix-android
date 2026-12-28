package com.kinetix.shop.fakes

import com.kinetix.shop.services.realtime.JitterSource

class FakeJitterSource(
    var nextFractionValue: Double = 0.0,
) : JitterSource {
    override fun nextFraction(): Double {
        return nextFractionValue
    }
}
