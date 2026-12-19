package pt.uptomar.dam2026.apisfield.sensors

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Testes da decisão do [LocationProvider]: o que acontece sem permissão, com a localização
 * desligada, sem posição e com posição; e o limite de precisão do aviso (30 m).
 */
class LocationOutcomeTest {

    private val fix = GpsFix(latitude = 39.6036, longitude = -8.4091, accuracyMeters = 8f)

    @Test
    fun withoutPermission_doesNotAskTheGps() = runTest {
        var asked = false
        val outcome = LocationOutcome.resolve(hasPermission = false, locationEnabled = true) {
            asked = true
            fix
        }
        assertEquals(LocationOutcome.PermissionDenied, outcome)
        assertFalse(asked)
    }

    @Test
    fun locationOff_doesNotAskTheGps() = runTest {
        var asked = false
        val outcome = LocationOutcome.resolve(hasPermission = true, locationEnabled = false) {
            asked = true
            fix
        }
        assertEquals(LocationOutcome.LocationOff, outcome)
        assertFalse(asked)
    }

    @Test
    fun noFix_isUnavailable() = runTest {
        val outcome = LocationOutcome.resolve(hasPermission = true, locationEnabled = true) { null }
        assertEquals(LocationOutcome.Unavailable, outcome)
    }

    @Test
    fun fix_isFound() = runTest {
        val outcome = LocationOutcome.resolve(hasPermission = true, locationEnabled = true) { fix }
        assertEquals(LocationOutcome.Found(fix), outcome)
    }

    @Test
    fun accuracyUpTo30Meters_isGood() {
        assertTrue(fix.copy(accuracyMeters = 30f).isAccurate)
        assertFalse(fix.copy(accuracyMeters = 30.1f).isAccurate)
    }

    @Test
    fun approximateLocation_isNotAccurate() {
        // Com a "localização aproximada" do Android 12+, a precisão anda pelos 2 km.
        assertFalse(fix.copy(accuracyMeters = 2000f).isAccurate)
    }

    @Test
    fun accuracyIsRoundedToWholeMeters() {
        assertEquals(8, fix.copy(accuracyMeters = 7.6f).roundedAccuracyMeters)
        assertEquals(1, fix.copy(accuracyMeters = 0.3f).roundedAccuracyMeters)
    }

    @Test
    fun unknownAccuracy_isNotAccurate() {
        // Quando o Android não sabe a precisão, não se pode dizer que é boa.
        val unknown = fix.copy(accuracyMeters = null)
        assertFalse(unknown.isAccurate)
        assertNull(unknown.roundedAccuracyMeters)
    }
}
