package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes dos limiares dos sensores, sobretudo do valor exato de cada limite, que ainda é normal. */
class HiveThresholdsTest {

    @Test
    fun interiorTemperatureAbove37IsHigh() {
        assertFalse(HiveThresholds.isTemperatureHigh(37.0))
        assertTrue(HiveThresholds.isTemperatureHigh(37.1))
    }

    @Test
    fun co2Above3500IsHigh() {
        assertFalse(HiveThresholds.isCo2High(3500.0))
        assertTrue(HiveThresholds.isCo2High(3500.1))
    }

    @Test
    fun batteryBelow20IsLow() {
        assertFalse(HiveThresholds.isBatteryLow(20))
        assertTrue(HiveThresholds.isBatteryLow(19))
    }

    @Test
    fun signalBelow30IsWeak() {
        assertFalse(HiveThresholds.isSignalWeak(30))
        assertTrue(HiveThresholds.isSignalWeak(29))
    }
}
