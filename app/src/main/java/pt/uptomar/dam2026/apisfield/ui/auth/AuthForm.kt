package pt.uptomar.dam2026.apisfield.ui.auth

import pt.uptomar.dam2026.apisfield.data.remote.ApiError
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
