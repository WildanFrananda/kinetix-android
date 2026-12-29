package com.kinetix.shop.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
            ?: throw IllegalStateException("targetAppId instrumentation argument is required")

        rule.collect(
            packageName = packageName,
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()

            device.wait(Until.hasObject(By.pkg(packageName)), UI_WAIT_TIMEOUT_MILLIS)
            device.waitForIdle()

            val homeGrid = device.findObject(By.scrollable(true))
            if (homeGrid != null) {
                homeGrid.setGestureMargin(device.displayWidth / 5)
                homeGrid.fling(Direction.DOWN)
                device.waitForIdle()
                homeGrid.fling(Direction.UP)
                device.waitForIdle()
            }

            val searchTab = device.findObject(By.text("Search"))
                ?: device.findObject(By.text("Cari"))
            if (searchTab != null) {
                searchTab.click()
                device.waitForIdle()
            }

            val cartTab = device.findObject(By.text("Cart"))
                ?: device.findObject(By.text("Keranjang"))
            if (cartTab != null) {
                cartTab.click()
                device.waitForIdle()
            }

            val homeTab = device.findObject(By.text("Home"))
                ?: device.findObject(By.text("Beranda"))
            if (homeTab != null) {
                homeTab.click()
                device.waitForIdle()
            }
        }
    }

    private companion object {
        private const val UI_WAIT_TIMEOUT_MILLIS = 5_000L
    }
}
