package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Testes da saudação, sobretudo das horas em que muda. */
class GreetingTest {

    @Test
    fun morningFromSixToThirteen() {
        assertEquals(Greeting.GOOD_MORNING, Greeting.forHour(6))
        assertEquals(Greeting.GOOD_MORNING, Greeting.forHour(12))
    }

    @Test
    fun afternoonFromThirteenToTwenty() {
        assertEquals(Greeting.GOOD_AFTERNOON, Greeting.forHour(13))
        assertEquals(Greeting.GOOD_AFTERNOON, Greeting.forHour(19))
    }

    @Test
    fun eveningFromTwentyToSix() {
        assertEquals(Greeting.GOOD_EVENING, Greeting.forHour(20))
        assertEquals(Greeting.GOOD_EVENING, Greeting.forHour(0))
        assertEquals(Greeting.GOOD_EVENING, Greeting.forHour(5))
    }

    @Test
    fun firstNameIsWhatComesBeforeTheSpace() {
        assertEquals("André", firstName("André Vassalo"))
        assertEquals("Maria", firstName("  Maria  "))
        assertEquals("", firstName(""))
    }
}
