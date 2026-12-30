package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.uptomar.dam2026.apisfield.apiary

/** Testes do [Geo]: distâncias conhecidas e a escolha do apiário mais próximo. */
class GeoTest {

    private val here = GeoPoint(39.6, -8.4)

    /** Um apiário a [meters] metros para norte de [here]: um grau de latitude são 111 195 m. */
    private fun apiaryAt(meters: Double, id: Int = 1) = apiary(id).copy(latitude = 39.6 + meters / 111_194.93, longitude = -8.4)

    // ---- Distâncias ----

    @Test
    fun samePointIsAtZeroMeters() = assertEquals(0.0, Geo.distanceMeters(here, here), 0.0)

    @Test
    fun oneDegreeOfLatitudeIsAbout111Km() =
        assertEquals(111_195.0, Geo.distanceMeters(GeoPoint(39.0, -8.0), GeoPoint(40.0, -8.0)), 1.0)

    @Test
    fun oneDegreeOfLongitudeIsShorterAwayFromTheEquator() {
        assertEquals(111_195.0, Geo.distanceMeters(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)), 1.0)
        assertEquals(55_597.0, Geo.distanceMeters(GeoPoint(60.0, 0.0), GeoPoint(60.0, 1.0)), 5.0)
    }

    @Test
    fun lisbonToPortoIsAbout274Km() {
        val lisbon = GeoPoint(38.7223, -9.1393)
        val porto = GeoPoint(41.1579, -8.6291)

        assertEquals(274_000.0, Geo.distanceMeters(lisbon, porto), 1_000.0)
        assertEquals(Geo.distanceMeters(lisbon, porto), Geo.distanceMeters(porto, lisbon), 1e-6)
    }

    @Test
    fun crossingThe180MeridianTakesTheShortWay() =
        assertEquals(222_390.0, Geo.distanceMeters(GeoPoint(0.0, 179.0), GeoPoint(0.0, -179.0)), 2.0)

    @Test
    fun oppositePointsAreHalfTheEarthApart() =
        assertEquals(20_015_087.0, Geo.distanceMeters(GeoPoint(0.0, 0.0), GeoPoint(0.0, 180.0)), 1.0)

    // ---- Apiário mais próximo ----

    @Test
    fun nearestApiaryIsChosenWithItsDistance() {
        val nearest = Geo.nearestApiary(here, listOf(apiaryAt(500.0, id = 1), apiaryAt(23.0, id = 2), apiaryAt(90.0, id = 3)))!!

        assertEquals(2, nearest.apiary.id)
        assertEquals(23.0, nearest.distanceMeters, 0.1)
    }

    @Test
    fun inATieTheFirstOfTheListWins() {
        val nearest = Geo.nearestApiary(here, listOf(apiaryAt(50.0, id = 7), apiaryAt(50.0, id = 3)))

        assertEquals(7, nearest?.apiary?.id)
    }

    @Test
    fun withoutApiariesThereIsNoNearest() = assertNull(Geo.nearestApiary(here, emptyList()))

    @Test
    fun upTo100MetersCountsAsBeingThere() {
        assertTrue(NearestApiary(apiary(), 100.0).isHere)
        assertFalse(NearestApiary(apiary(), 100.1).isHere)
        assertTrue(Geo.isAt(here, apiaryAt(99.9)))
        assertFalse(Geo.isAt(here, apiaryAt(100.1)))
        assertTrue(Geo.nearestApiary(here, listOf(apiaryAt(99.9)))!!.isHere)
        assertFalse(Geo.nearestApiary(here, listOf(apiaryAt(100.1)))!!.isHere)
    }
}
