package pt.uptomar.dam2026.apisfield.ui.auth

import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.domain.FieldError
import pt.uptomar.dam2026.apisfield.ui.common.UiText

/** Campos dos formulários de login e registo. */
enum class Field { NAME, EMAIL, PASSWORD, CONFIRMATION }

/**
 * Estado de um formulário de autenticação, observado pela Activity.
 *
 * @property errors mensagem de erro de cada campo (os campos sem erro não aparecem no mapa).
 * @property isSubmitting true enquanto o pedido está a decorrer: o botão fica desativado e aparece o progresso.
 * @property message erro geral, que não pertence a nenhum campo (ex.: sem ligação).
 * @property isDone true quando a sessão foi iniciada: a Activity abre o ecrã principal.
 */
data class FormUiState(
    val errors: Map<Field, UiText> = emptyMap(),
    val isSubmitting: Boolean = false,
    val message: UiText? = null,
    val isDone: Boolean = false,
)

/** Mensagem de `strings.xml` para cada motivo de recusa de um campo. */
fun FieldError.text(): UiText = UiText.Resource(
    when (this) {
        FieldError.REQUIRED -> R.string.field_required
        FieldError.INVALID_EMAIL -> R.string.field_email_invalid
        FieldError.WEAK_PASSWORD -> R.string.field_password_weak
        FieldError.NAME_LENGTH -> R.string.field_name_length
        FieldError.CONFIRMATION_MISMATCH -> R.string.field_confirmation_mismatch
    }
)

/**
 * Converte os erros por campo de um 400 da API nos campos do formulário.
 * A API usa os nomes do contrato (`name`, `email`, `password`); mostra-se a primeira mensagem de cada um.
 */
fun ApiError.Validation.byField(): Map<Field, UiText> = buildMap {
    val fields = mapOf("name" to Field.NAME, "email" to Field.EMAIL, "password" to Field.PASSWORD)
    for ((apiName, messages) in errors) {
        val field = fields[apiName] ?: continue
        messages.firstOrNull()?.let { put(field, UiText.Literal(it)) }
    }
}
