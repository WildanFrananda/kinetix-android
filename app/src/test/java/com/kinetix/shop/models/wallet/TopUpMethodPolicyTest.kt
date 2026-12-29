package com.kinetix.shop.models.wallet

import com.kinetix.shop.models.ids.TopUpReference
import java.math.BigDecimal
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopUpMethodPolicyTest {
    @Test
    fun estimatesFlatAndCeilingBasisPointAdminFeesMatchingBackendPolicy() {
        val vaPolicy = TopUpMethodPolicy(
            method = TopUpPaymentMethod.MIDTRANS_VA,
            minimumAmount = BigDecimal("20000"),
            adminFeeType = TopUpAdminFeeType.FLAT,
            adminFeeAmount = BigDecimal("4500"),
            adminFeeBps = 0,
            expiryMinutes = 120,
            supportedBanks = persistentListOf(VirtualAccountBank.BCA),
        )
        assertEquals(BigDecimal("4500"), vaPolicy.estimateAdminFee(BigDecimal("20000")))
        assertEquals(BigDecimal("4500"), vaPolicy.estimateAdminFee(BigDecimal("500000")))
        assertNull(vaPolicy.estimateAdminFee(BigDecimal.ZERO))
        assertNull(vaPolicy.estimateAdminFee(BigDecimal("-100")))

        val qrisPolicy = TopUpMethodPolicy(
            method = TopUpPaymentMethod.MIDTRANS_QRIS,
            minimumAmount = BigDecimal("1000"),
            adminFeeType = TopUpAdminFeeType.PERCENTAGE_BPS_CEIL,
            adminFeeAmount = BigDecimal.ZERO,
            adminFeeBps = 70,
            expiryMinutes = 15,
            supportedBanks = persistentListOf(),
        )
        assertEquals(BigDecimal("7"), qrisPolicy.estimateAdminFee(BigDecimal("1000")))
        assertEquals(BigDecimal("11"), qrisPolicy.estimateAdminFee(BigDecimal("1500")))
        assertEquals(BigDecimal("700"), qrisPolicy.estimateAdminFee(BigDecimal("100000")))

        val zeroBpsPolicy = qrisPolicy.copy(adminFeeBps = 0)
        assertEquals(BigDecimal.ZERO, zeroBpsPolicy.estimateAdminFee(BigDecimal("50000")))

        val unknownPolicy = qrisPolicy.copy(adminFeeType = TopUpAdminFeeType.UNKNOWN)
        assertNull(unknownPolicy.estimateAdminFee(BigDecimal("50000")))
    }

    @Test
    fun computesPendingSlotAvailabilityFromLiveCounts() {
        val openPolicy = TopUpPolicy(
            currency = "IDR",
            maximumAmount = BigDecimal("2000000"),
            maximumWalletBalance = BigDecimal("2000000"),
            maximumPendingCount = 1,
            activePendingCount = 0,
            activePendingReferenceNumber = null,
            methods = persistentMapOf(),
        )
        assertFalse(openPolicy.isPendingSlotFull)

        val fullPolicy = openPolicy.copy(
            activePendingCount = 1,
            activePendingReferenceNumber = TopUpReference("TOPUP-20261224-0001"),
        )
        assertTrue(fullPolicy.isPendingSlotFull)

        val unlimitedPolicy = openPolicy.copy(
            maximumPendingCount = 0,
            activePendingCount = 2,
        )
        assertFalse(unlimitedPolicy.isPendingSlotFull)
    }
}
