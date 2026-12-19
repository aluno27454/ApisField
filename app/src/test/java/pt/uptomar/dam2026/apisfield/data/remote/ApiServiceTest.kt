package pt.uptomar.dam2026.apisfield.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.remote.dto.LoginRequest
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Testes da camada de rede contra um servidor falso (MockWebServer), sem precisar da API real.
 *
 * Cada teste define a resposta do servidor, faz a chamada através de [safeApiCall] e verifica
 * o resultado. Referência: https://github.com/square/okhttp/tree/master/mockwebserver
 */
class ApiServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var api: ApiService
    private var token: String? = null

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = createApiService(
            baseUrl = server.url("/").toString(),
            tokenProvider = { token },
            logRequests = false,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun respond(code: Int, body: String) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    @Test
    fun starterHiveWithNullCo2IsConvertedToDomain() = runTest {
        respond(
            200,
            """
            [{"id": 1, "name": "Colmeia 1", "model": "starter", "status": "warning",
              "apiaryId": 3, "apiaryName": "Apiário do Nabão",
              "location": {"latitude": 39.6, "longitude": -8.4, "label": "Apiário"},
              "sensors": {"tempInterior": 34.5, "tempExterior": 12.0, "humidity": 60.0,
                          "weight": 41.2, "co2": null, "battery": 15, "signal": 80,
                          "waspDetected": false},
              "lastUpdate": "2026-11-13T10:57:00Z", "ownerId": 7}]
            """.trimIndent(),
        )

        val result = safeApiCall { api.getHives().map { it.toDomain() } }

        val hive = (result as ApiResult.Success).data.single()
        assertEquals(HiveModel.STARTER, hive.model)
        assertEquals(HiveStatus.WARNING, hive.status)
        assertNull(hive.sensors.co2)
        assertEquals(3, hive.apiaryId)
        assertEquals("Apiário do Nabão", hive.apiaryName)
        assertEquals("/api/hives", server.takeRequest().path)
    }

    @Test
    fun historyWithZeroValueHasNoData() = runTest {
        respond(
            200,
            """
            {"temperature": [{"label": "Seg", "date": "2026-11-09", "value": 0},
                             {"label": "Ter", "date": "2026-11-10", "value": 34.1}],
             "weight": [], "co2": []}
            """.trimIndent(),
        )

        val history = (safeApiCall { api.getHiveHistory(1).toDomain() } as ApiResult.Success).data

        assertNull(history.temperature[0].value)
        assertEquals(34.1, history.temperature[1].value!!, 0.001)
    }

    @Test
    fun tokenIsSentInTheAuthorizationHeader() = runTest {
        token = "abc123"
        respond(200, """{"id": 7, "name": "André", "email": "a@b.pt", "role": "user"}""")

        safeApiCall { api.me() }

        assertEquals("Bearer abc123", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun withoutTokenThereIsNoAuthorizationHeader() = runTest {
        respond(200, """{"status": "ok"}""")

        safeApiCall { api.health() }

        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun response401GivesUnauthorized() = runTest {
        respond(401, "")

        val result = safeApiCall { api.getHives() }

        assertEquals(ApiResult.Failure(ApiError.Unauthorized), result)
    }

    @Test
    fun response400ReturnsFieldErrorsInCamelCase() = runTest {
        respond(
            400,
            """
            {"type": "https://tools.ietf.org/html/rfc9110#section-15.5.1",
             "title": "One or more validation errors occurred.", "status": 400,
             "errors": {"Email": ["O email não é válido."],
                        "Password": ["A palavra-passe tem de ter pelo menos 8 caracteres."]}}
            """.trimIndent(),
        )

        val result = safeApiCall { api.login(LoginRequest("a@b.pt", "x")) }

        val error = (result as ApiResult.Failure).error as ApiError.Validation
        assertEquals(listOf("O email não é válido."), error.errors["email"])
        assertTrue(error.errors.containsKey("password"))
    }

    @Test
    fun serverDownGivesNoConnection() = runTest {
        // Desliga o servidor antes do pedido: a ligação é recusada, como sem rede.
        server.shutdown()

        val result = safeApiCall { api.getHives() }

        assertEquals(ApiResult.Failure(ApiError.NoConnection), result)
    }

    @Test
    fun unknownStatusGivesInvalidResponse() = runTest {
        respond(
            200,
            """
            {"id": 1, "name": "C", "model": "pro", "status": "zombie",
             "apiaryId": 1, "apiaryName": "A",
             "location": {"latitude": 0, "longitude": 0, "label": ""},
             "sensors": {"tempInterior": 0, "tempExterior": 0, "humidity": 0, "weight": 0,
                         "co2": 400, "battery": 100, "signal": 100, "waspDetected": false},
             "lastUpdate": "2026-11-13T10:57:00Z", "ownerId": 1}
            """.trimIndent(),
        )

        val result = safeApiCall { api.getHive(1).toDomain() }

        assertEquals(ApiResult.Failure(ApiError.InvalidResponse), result)
    }
}
