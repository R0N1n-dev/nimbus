package com.nimbus.downloader.core.domain.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryPolicyTest {

    @Test
    fun `no throttling when saver disabled`() {
        assertEquals(32, BatteryPolicy.connections(32, saverEnabled = false, levelPercent = 5, charging = false))
    }

    @Test
    fun `no throttling while charging`() {
        assertEquals(32, BatteryPolicy.connections(32, saverEnabled = true, levelPercent = 5, charging = true))
    }

    @Test
    fun `single connection under threshold`() {
        assertEquals(1, BatteryPolicy.connections(32, saverEnabled = true, levelPercent = 14, charging = false))
    }

    @Test
    fun `full connections at threshold`() {
        assertEquals(32, BatteryPolicy.connections(32, saverEnabled = true, levelPercent = 15, charging = false))
    }

    @Test
    fun `sane level values only throttle`() {
        assertEquals(32, BatteryPolicy.connections(32, saverEnabled = true, levelPercent = 101, charging = false))
        assertEquals(1, BatteryPolicy.connections(8, saverEnabled = true, levelPercent = 0, charging = false))
    }
}
