package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Testes de [fitWithin]: reduzir uma fotografia sem a deformar. */
class PhotoSizeTest {

    @Test
    fun largePhotoIsScaledByItsLongestSide() {
        assertEquals(1920 to 1440, fitWithin(4000, 3000, 1920))
        assertEquals(1440 to 1920, fitWithin(3000, 4000, 1920))
    }

    @Test
    fun smallPhotoIsNotEnlarged() {
        assertEquals(800 to 600, fitWithin(800, 600, 1920))
        assertEquals(1920 to 1080, fitWithin(1920, 1080, 1920))
    }

    @Test
    fun veryLongPhotoKeepsAtLeastOnePixel() = assertEquals(1920 to 1, fitWithin(100_000, 10, 1920))
}
