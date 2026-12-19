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
}
