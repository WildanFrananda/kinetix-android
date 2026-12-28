package com.kinetix.shop.services.realtime

interface JitterSource {
    fun nextFraction(): Double
}
