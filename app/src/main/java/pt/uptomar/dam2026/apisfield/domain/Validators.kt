package pt.uptomar.dam2026.apisfield.domain

import java.time.Instant

/**
 * Motivos pelos quais um campo de um formulário pode ser recusado.
 *
 * O domínio não conhece os textos: a UI converte cada motivo numa mensagem de `strings.xml`.
 * Assim as regras podem ser testadas sem Android.
 */
enum class FieldError {
    REQUIRED,
    INVALID_EMAIL,
    WEAK_PASSWORD,
    NAME_LENGTH,
    CONFIRMATION_MISMATCH,
    LABEL_LENGTH,
    INVALID_LATITUDE,
    INVALID_LONGITUDE,
    FUTURE_DATE,
    TREATMENT_LENGTH,
    NOTES_LENGTH,
}

/**
 * Regras de validação dos formulários, iguais às da API (secção "Validação" de docs/CONTRATO.md).
 *
 * Validar na app antes de enviar evita um pedido à rede que já se sabe que vai falhar, e mostra o
 * erro logo junto do campo. A API valida na mesma, porque a app não é a única forma de lhe chegar.
 *
 * Cada função devolve null se o valor for válido, ou o [FieldError] se não for.
 */
object Validators {

    /** Tamanho máximo do email no contrato. */
    private const val EMAIL_MAX = 120

    /**
     * Formato simples de email: texto, @, domínio com ponto, sem espaços.
     * Não se usa android.util.Patterns.EMAIL_ADDRESS para estas regras correrem em testes sem Android.
     */
    private val EMAIL_FORMAT = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun email(value: String): FieldError? {
        val email = value.trim()
        return when {
            email.isEmpty() -> FieldError.REQUIRED
            email.length > EMAIL_MAX || !EMAIL_FORMAT.matches(email) -> FieldError.INVALID_EMAIL
            else -> null
        }
    }

    /** Pelo menos 8 caracteres, com pelo menos uma letra e um dígito. */
    fun newPassword(value: String): FieldError? = when {
        value.isEmpty() -> FieldError.REQUIRED
        value.length < 8 || value.none { it.isLetter() } || value.none { it.isDigit() } -> FieldError.WEAK_PASSWORD
        else -> null
    }

    /**
     * No login só se exige que a palavra-passe venha preenchida: as regras de força aplicam-se
     * ao criar a conta, e uma conta antiga podia ter sido criada com outras regras.
     */
    fun loginPassword(value: String): FieldError? = if (value.isEmpty()) FieldError.REQUIRED else null

    /** Entre 2 e 60 caracteres, sem contar os espaços nas pontas. */
    fun name(value: String): FieldError? {
        val name = value.trim()
        return when {
            name.isEmpty() -> FieldError.REQUIRED
            name.length !in 2..60 -> FieldError.NAME_LENGTH
            else -> null
        }
    }

    fun confirmation(password: String, confirmation: String): FieldError? = when {
        confirmation.isEmpty() -> FieldError.REQUIRED
        confirmation != password -> FieldError.CONFIRMATION_MISMATCH
        else -> null
    }

    /** Descrição do local de um apiário: opcional, até 100 caracteres sem contar os espaços nas pontas. */
    fun label(value: String): FieldError? =
        if (value.trim().length > LABEL_MAX) FieldError.LABEL_LENGTH else null

    /** Latitude em graus decimais, entre -90 e 90. Aceita vírgula ou ponto ([Coordinates.parse]). */
    fun latitude(value: String): FieldError? = coordinate(value, LATITUDE_MAX, FieldError.INVALID_LATITUDE)

    /** Longitude em graus decimais, entre -180 e 180. */
    fun longitude(value: String): FieldError? = coordinate(value, LONGITUDE_MAX, FieldError.INVALID_LONGITUDE)

    private fun coordinate(value: String, max: Double, invalid: FieldError): FieldError? {
        if (value.isBlank()) return FieldError.REQUIRED
        val number = Coordinates.parse(value) ?: return invalid
        return if (number in -max..max) null else invalid
    }

    /** Uma visita não pode ser marcada para depois de [now]: regista-se o que já se fez. */
    fun visitDate(date: Instant, now: Instant): FieldError? =
        if (date.isAfter(now)) FieldError.FUTURE_DATE else null

    /** Tratamento aplicado numa visita: opcional, até 200 caracteres sem contar os espaços nas pontas. */
    fun treatment(value: String): FieldError? =
        if (value.trim().length > TREATMENT_MAX) FieldError.TREATMENT_LENGTH else null

    /** Notas de uma visita: opcionais, até 500 caracteres sem contar os espaços nas pontas. */
    fun notes(value: String): FieldError? =
        if (value.trim().length > NOTES_MAX) FieldError.NOTES_LENGTH else null

    private const val LABEL_MAX = 100
    private const val TREATMENT_MAX = 200
    private const val NOTES_MAX = 500
    private const val LATITUDE_MAX = 90.0
    private const val LONGITUDE_MAX = 180.0
}
