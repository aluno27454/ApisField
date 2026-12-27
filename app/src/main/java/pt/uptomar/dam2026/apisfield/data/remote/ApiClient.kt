package pt.uptomar.dam2026.apisfield.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/** Tempo máximo de espera por ligação, leitura e escrita. Acima disto o pedido falha com NoConnection. */
private const val TIMEOUT_SECONDS = 15L

/**
 * Cria o cliente HTTP da API, partilhado pelo [ApiService] e pelo Coil, que com ele descarrega as
 * fotografias já com o token.
 *
 * @param tokenProvider devolve o token da sessão atual, ou null se não houver sessão.
 * @param onSessionExpired chamada quando a API responde 401 a um pedido com token.
 * @param logRequests se true, escreve no Logcat cada pedido e resposta. Só deve ser true
 * em debug: em release o Logcat ficaria com o token e os dados do utilizador.
 */
fun createHttpClient(
    tokenProvider: () -> String?,
    logRequests: Boolean,
    onSessionExpired: () -> Unit = {},
): OkHttpClient =
    OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(AuthInterceptor(tokenProvider, onSessionExpired))
        .apply {
            if (logRequests) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY))
            }
        }
        .build()

/**
 * Cria o [ApiService].
 *
 * @param baseUrl endereço da API, terminado em `/` (vem de `BuildConfig.API_BASE_URL`).
 * @param client ver [createHttpClient].
 */
fun createApiService(baseUrl: String, client: OkHttpClient): ApiService =
    Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ApiService::class.java)

/** O mesmo, com um cliente HTTP só para ele. Serve para os testes. */
fun createApiService(
    baseUrl: String,
    tokenProvider: () -> String?,
    logRequests: Boolean,
    onSessionExpired: () -> Unit = {},
): ApiService = createApiService(baseUrl, createHttpClient(tokenProvider, logRequests, onSessionExpired))

/** Corpo de pedido para enviar uma fotografia JPEG à API. */
fun ByteArray.jpegBody(): RequestBody = toRequestBody("image/jpeg".toMediaType())
