package com.kinetix.shop.fakes

import com.kinetix.shop.services.notification.DeviceVerificationScheduler

class FakeDeviceVerificationScheduler : DeviceVerificationScheduler {
    var scheduleCalls: Int = 0

    override fun scheduleVerification() {
        scheduleCalls += 1
    }
}
