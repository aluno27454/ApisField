package pt.uptomar.dam2026.apisfield.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Testes das regras de validação (as mesmas da secção "Validação" do contrato da API). */
class ValidatorsTest {

    @Test
    fun validEmailPassesEvenWithSurroundingSpaces() {
        assertNull(Validators.email("  andre@apisfield.pt "))
    }

    @Test
    fun emptyOrMalformedEmailIsRejected() {
        assertEquals(FieldError.REQUIRED, Validators.email("   "))
        assertEquals(FieldError.INVALID_EMAIL, Validators.email("andre@apisfield"))
        assertEquals(FieldError.INVALID_EMAIL, Validators.email("andre apisfield.pt"))
        assertEquals(FieldError.INVALID_EMAIL, Validators.email("a".repeat(116) + "@x.pt")) // 121 caracteres
    }

    @Test
    fun newPasswordNeeds8CharactersWithLetterAndDigit() {
        assertNull(Validators.newPassword("Abelha26"))
        assertEquals(FieldError.WEAK_PASSWORD, Validators.newPassword("Abc123")) // curta
        assertEquals(FieldError.WEAK_PASSWORD, Validators.newPassword("12345678")) // sem letras
        assertEquals(FieldError.WEAK_PASSWORD, Validators.newPassword("abelhamel")) // sem dígitos
        assertEquals(FieldError.REQUIRED, Validators.newPassword(""))
    }

    @Test
    fun loginPasswordOnlyNeedsToBeFilledIn() {
        assertNull(Validators.loginPassword("x"))
        assertEquals(FieldError.REQUIRED, Validators.loginPassword(""))
    }

    @Test
    fun nameHasBetween2And60Characters() {
        assertNull(Validators.name("Al"))
        assertNull(Validators.name("a".repeat(60)))
        assertEquals(FieldError.NAME_LENGTH, Validators.name(" A "))
        assertEquals(FieldError.NAME_LENGTH, Validators.name("a".repeat(61)))
        assertEquals(FieldError.REQUIRED, Validators.name(""))
    }

    @Test
    fun confirmationMustMatch() {
        assertNull(Validators.confirmation("Abelha26", "Abelha26"))
        assertEquals(FieldError.CONFIRMATION_MISMATCH, Validators.confirmation("Abelha26", "abelha26"))
        assertEquals(FieldError.REQUIRED, Validators.confirmation("Abelha26", ""))
    }

    @Test
    fun labelIsOptionalUpTo100Characters() {
        assertNull(Validators.label(""))
        assertNull(Validators.label("a".repeat(100)))
        assertNull(Validators.label(" " + "a".repeat(100) + " "))
        assertEquals(FieldError.LABEL_LENGTH, Validators.label("a".repeat(101)))
    }

    @Test
    fun latitudeBetweenMinus90And90() {
        assertNull(Validators.latitude("39.6036"))
        assertNull(Validators.latitude("-90"))
        assertNull(Validators.latitude("90"))
        assertEquals(FieldError.INVALID_LATITUDE, Validators.latitude("90.0001"))
        assertEquals(FieldError.INVALID_LATITUDE, Validators.latitude("norte"))
        assertEquals(FieldError.REQUIRED, Validators.latitude(" "))
    }

    @Test
    fun longitudeBetweenMinus180And180() {
        assertNull(Validators.longitude("-8.4091"))
        assertNull(Validators.longitude("180"))
        assertEquals(FieldError.INVALID_LONGITUDE, Validators.longitude("-180.5"))
        assertEquals(FieldError.REQUIRED, Validators.longitude(""))
    }

    @Test
    fun coordinatesAcceptCommaAsDecimalSeparator() {
        // O teclado português pode só ter a vírgula.
        assertNull(Validators.latitude("39,6036"))
        assertEquals(39.6036, Coordinates.parse(" 39,6036 ")!!, 0.0)
        assertEquals(-8.4091, Coordinates.parse("-8.4091")!!, 0.0)
    }

    @Test
    fun coordinatesRejectWhatIsNotANumber() {
        assertNull(Coordinates.parse(""))
        assertNull(Coordinates.parse("39.6.1"))
        assertNull(Coordinates.parse("NaN"))
        assertNull(Coordinates.parse("Infinity"))
        assertNull(Coordinates.parse("1e2"))
    }

    @Test
    fun coordinatesAreWrittenWith6DecimalsAndADot() {
        // 6 casas decimais são cerca de 10 cm: mais do que isso o GPS não sabe.
        assertEquals("39.603600", Coordinates.format(39.6036))
        assertEquals("-8.409123", Coordinates.format(-8.4091234))
    }
}
