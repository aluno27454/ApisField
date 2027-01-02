package pt.uptomar.dam2026.apisfield.data.remote

import okhttp3.RequestBody
import okhttp3.ResponseBody
import pt.uptomar.dam2026.apisfield.data.remote.dto.AlertDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.ApiaryDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.ApiaryRequest
import pt.uptomar.dam2026.apisfield.data.remote.dto.AuthResultDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.HealthDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.HiveDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.HiveHistoryDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.HiveRequest
import pt.uptomar.dam2026.apisfield.data.remote.dto.LoginRequest
import pt.uptomar.dam2026.apisfield.data.remote.dto.PhotoIdDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.RegisterRequest
import pt.uptomar.dam2026.apisfield.data.remote.dto.UserDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.VisitDto
import pt.uptomar.dam2026.apisfield.data.remote.dto.VisitRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Rotas da API ApisField (contrato em docs/CONTRATO.md do repositório ApisField-API).
 *
 * É uma interface: o Retrofit gera a implementação a partir das anotações. Cada função é
 * `suspend`, por isso corre numa coroutine sem bloquear a thread principal.
 *
 * Se a API responder com um código de erro (4xx/5xx), o Retrofit lança `HttpException`;
 * sem rede, o OkHttp lança `IOException`. Por isso as chamadas fazem-se sempre dentro de
 * [safeApiCall], que converte essas exceções em [ApiError].
 *
 * As rotas que respondem 204 (sem corpo) devolvem [Unit].
 *
 * Referência: https://square.github.io/retrofit/
 */
interface ApiService {

    // ---- Estado da API ----
    @GET("api/health")
    suspend fun health(): HealthDto

    // ---- Autenticação ----
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResultDto

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResultDto

    @GET("api/me")
    suspend fun me(): UserDto

    // ---- Apiários ----
    /** Cada apiário vem com o número de colmeias e o pior estado entre elas. */
    @GET("api/apiaries")
    suspend fun getApiaries(): List<ApiaryDto>

    @GET("api/apiaries/{id}")
    suspend fun getApiary(@Path("id") id: Int): ApiaryDto

    @POST("api/apiaries")
    suspend fun createApiary(@Body body: ApiaryRequest): ApiaryDto

    @PUT("api/apiaries/{id}")
    suspend fun updateApiary(@Path("id") id: Int, @Body body: ApiaryRequest): ApiaryDto

    /** 409 se o apiário ainda tiver colmeias: apagam-se ou mudam-se de apiário primeiro. */
    @DELETE("api/apiaries/{id}")
    suspend fun deleteApiary(@Path("id") id: Int)

    // ---- Colmeias ----
    /** Com [apiaryId], só as colmeias desse apiário; sem ele (null), o Retrofit não põe o parâmetro e vêm todas. */
    @GET("api/hives")
    suspend fun getHives(@Query("apiaryId") apiaryId: Int? = null): List<HiveDto>

    @GET("api/hives/{id}")
    suspend fun getHive(@Path("id") id: Int): HiveDto

    @GET("api/hives/{id}/history")
    suspend fun getHiveHistory(@Path("id") id: Int): HiveHistoryDto

    @POST("api/hives")
    suspend fun createHive(@Body body: HiveRequest): HiveDto

    @PUT("api/hives/{id}")
    suspend fun updateHive(@Path("id") id: Int, @Body body: HiveRequest): HiveDto

    @DELETE("api/hives/{id}")
    suspend fun deleteHive(@Path("id") id: Int)

    // ---- Alertas ----
    @GET("api/alerts")
    suspend fun getAlerts(): List<AlertDto>

    @PATCH("api/alerts/{id}/read")
    suspend fun markAlertRead(@Path("id") id: Int): AlertDto

    @PATCH("api/alerts/read-all")
    suspend fun markAllAlertsRead()

    // ---- Visitas ----
    /** Sem [hiveId], devolve as visitas de todas as colmeias do utilizador. */
    @GET("api/visits")
    suspend fun getVisits(@Query("hiveId") hiveId: Int? = null): List<VisitDto>

    @GET("api/visits/{id}")
    suspend fun getVisit(@Path("id") id: Int): VisitDto

    /**
     * 201 com a visita criada, ou 200 com a que já existe, se a API já tiver recebido o `clientId` do
     * [body]. Devolve a [Response] para se ver qual foi; com ela, um erro 4xx/5xx não lança exceção.
     */
    @POST("api/hives/{hiveId}/visits")
    suspend fun createVisit(@Path("hiveId") hiveId: Int, @Body body: VisitRequest): Response<VisitDto>

    @PUT("api/visits/{id}")
    suspend fun updateVisit(@Path("id") id: Int, @Body body: VisitRequest): VisitDto

    @DELETE("api/visits/{id}")
    suspend fun deleteVisit(@Path("id") id: Int)

    /**
     * O corpo é a fotografia em JPEG (ver [jpegBody]). Se a API já tiver recebido uma com o mesmo
     * [clientId] (um UUID) nesta visita, devolve o id dessa e não guarda outra.
     */
    @POST("api/visits/{id}/photos")
    suspend fun uploadVisitPhoto(
        @Path("id") visitId: Int,
        @Query("clientId") clientId: String,
        @Body jpeg: RequestBody,
    ): PhotoIdDto

    // ---- Fotografias ----
    @GET("api/photos/{id}")
    suspend fun getPhoto(@Path("id") id: Int): ResponseBody

    @DELETE("api/photos/{id}")
    suspend fun deletePhoto(@Path("id") id: Int)
}
