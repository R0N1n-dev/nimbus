package com.nimbus.downloader.queue

import com.nimbus.downloader.core.domain.model.NetworkConstraint
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConstraintCheckerTest {

    @Test
    fun `wifi only is satisfied by validated wifi`() {
        assertTrue(ConstraintChecker.wifiSatisfied(validated = true, onWifi = true, onEthernet = false))
    }

    @Test
    fun `wifi only is satisfied by validated ethernet`() {
        assertTrue(ConstraintChecker.wifiSatisfied(validated = true, onWifi = false, onEthernet = true))
    }

    @Test
    fun `unvalidated network never satisfies wifi only`() {
        // Regression: (validated && wifi) || ethernet let unvalidated ethernet through.
        assertFalse(ConstraintChecker.wifiSatisfied(validated = false, onWifi = true, onEthernet = true))
        assertFalse(ConstraintChecker.wifiSatisfied(validated = false, onWifi = false, onEthernet = true))
    }

    @Test
    fun `no transport never satisfies wifi only`() {
        assertFalse(ConstraintChecker.wifiSatisfied(validated = true, onWifi = false, onEthernet = false))
    }

    @Test
    fun `any constraint always passes`() {
        assertTrue(
            ConstraintChecker.satisfies(
                NetworkConstraint.ANY,
                onWifi = false,
                isCharging = false,
            ),
        )
    }

    @Test
    fun `charging only requires charging`() {
        assertTrue(ConstraintChecker.satisfies(NetworkConstraint.CHARGING_ONLY, onWifi = false, isCharging = true))
        assertFalse(ConstraintChecker.satisfies(NetworkConstraint.CHARGING_ONLY, onWifi = true, isCharging = false))
    }

    @Test
    fun `wifi or charging accepts either`() {
        assertTrue(ConstraintChecker.satisfies(NetworkConstraint.WIFI_OR_CHARGING, onWifi = true, isCharging = false))
        assertTrue(ConstraintChecker.satisfies(NetworkConstraint.WIFI_OR_CHARGING, onWifi = false, isCharging = true))
        assertFalse(ConstraintChecker.satisfies(NetworkConstraint.WIFI_OR_CHARGING, onWifi = false, isCharging = false))
    }
}
