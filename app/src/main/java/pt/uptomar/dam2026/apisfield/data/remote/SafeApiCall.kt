package pt.uptomar.dam2026.apisfield.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.time.format.DateTimeParseException

/**
 * Resultado de uma chamada à API: [Success] com os dados ou [Failure] com o erro.
 *
 * Assim nenhum erro chega à UI como exceção: quem chama é obrigado a tratar os dois casos.
 */
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Failure(val error: ApiError) : ApiResult<Nothing>()
}

/**
 * Executa [call] e converte o resultado ou a exceção num [ApiResult].
 *
 * Exemplo: `safeApiCall { api.getHives().map { it.toDomain() } }`
 *
 * A conversão para modelos de domínio deve ser feita dentro de [call], para que um valor
 * desconhecido (ex.: um estado novo na API) também resulte em [ApiError.InvalidResponse].
 */
suspend fun <T> safeApiCall(call: suspend () -> T): ApiResult<T> = try {
    ApiResult.Success(call())
} catch (e: CancellationException) {
    // Uma coroutine cancelada (ex.: o utilizador saiu do ecrã) não é um erro: deixa-se seguir.
    throw e
} catch (e: HttpException) {
    ApiResult.Failure(httpError(e.code(), e.response()?.errorBody()?.string()))
} catch (e: IOException) {
    // Inclui sem rede, servidor desligado e tempo esgotado (SocketTimeoutException).
    ApiResult.Failure(ApiError.NoConnection)
} catch (e: JsonParseException) {
    ApiResult.Failure(ApiError.InvalidResponse)
} catch (e: DateTimeParseException) {
    ApiResult.Failure(ApiError.InvalidResponse)
} catch (e: IllegalArgumentException) {
    // Valor de enum desconhecido ao converter para o domínio.
    ApiResult.Failure(ApiError.InvalidResponse)
} catch (e: NullPointerException) {
    // O Gson não respeita a nulidade do Kotlin: se a API omitir um campo obrigatório, ele fica
    // a null e o erro só aparece ao convertê-lo para o domínio.
    ApiResult.Failure(ApiError.InvalidResponse)
}

/** Corpo de erro 400 do ASP.NET (`ValidationProblemDetails`); só interessa o mapa `errors`. */
private class ValidationProblem(val errors: Map<String, List<String>>?)

/** Classifica um código HTTP de erro. [body] só é lido nos 400, para extrair os erros por campo. */
internal fun httpError(code: Int, body: String?): ApiError = when (code) {
    400 -> ApiError.Validation(validationErrors(body))
    401 -> ApiError.Unauthorized
    403 -> ApiError.Forbidden
    404 -> ApiError.NotFound
    409 -> ApiError.Conflict
    else -> ApiError.Server(code)
}

/**
 * Extrai os erros por campo do corpo de um 400.
 *
 * O ASP.NET pode enviar o nome do campo com maiúscula inicial (`"Email"`); aqui passa-se
 * sempre para camelCase (`"email"`), igual aos nomes do contrato. Se o corpo não tiver o
 * formato esperado, devolve um mapa vazio: o formulário mostra então a mensagem geral.
 */
private fun validationErrors(body: String?): Map<String, List<String>> {
    if (body.isNullOrBlank()) return emptyMap()
    val problem = try {
        Gson().fromJson(body, ValidationProblem::class.java)
    } catch (e: JsonParseException) {
        return emptyMap()
    }
    return problem?.errors.orEmpty().mapKeys { (field, _) -> field.replaceFirstChar { it.lowercase() } }
}
