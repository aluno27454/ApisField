package pt.uptomar.dam2026.apisfield.data.remote

import androidx.annotation.StringRes
import pt.uptomar.dam2026.apisfield.R

/**
 * Erros que uma chamada à API pode devolver, já classificados.
 *
 * É uma sealed class: o compilador conhece todos os casos, por isso um `when (erro)` sem
 * `else` obriga a tratar cada um. Os repositórios decidem o que fazer (ver tabela em
 * docs/ARQUITETURA.md) e a UI mostra a mensagem de [message].
 */
sealed class ApiError {
    /** Sem rede, servidor inacessível ou tempo esgotado. */
    data object NoConnection : ApiError()

    /** 401: sem sessão ou token expirado. A app deve voltar ao login. */
    data object Unauthorized : ApiError()

    /** 403: autenticado, mas sem permissão para esta ação. */
    data object Forbidden : ApiError()

    /** 404: não existe, ou pertence a outro utilizador. */
    data object NotFound : ApiError()

    /** 409: conflito, por exemplo um email que já está registado. */
    data object Conflict : ApiError()

    /**
     * 400: a API rejeitou os dados.
     * @property errors mensagens por campo, com o nome do campo em camelCase (ex.: `"email"`),
     * para os formulários as mostrarem junto do campo certo.
     */
    data class Validation(val errors: Map<String, List<String>>) : ApiError()

    /** 5xx ou outro código inesperado. */
    data class Server(val code: Int) : ApiError()

    /** A API respondeu com sucesso, mas o conteúdo não tem a forma esperada. */
    data object InvalidResponse : ApiError()
}

/** Mensagem a mostrar ao utilizador para este erro. */
@StringRes
fun ApiError.message(): Int = when (this) {
    ApiError.NoConnection -> R.string.error_no_connection
    ApiError.Unauthorized -> R.string.error_unauthorized
    ApiError.Forbidden -> R.string.error_forbidden
    ApiError.NotFound -> R.string.error_not_found
    ApiError.Conflict -> R.string.error_conflict
    is ApiError.Validation -> R.string.error_validation
    is ApiError.Server -> R.string.error_server
    ApiError.InvalidResponse -> R.string.error_invalid_response
}
