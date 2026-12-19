package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.model.AlertType
import pt.uptomar.dam2026.apisfield.domain.model.Severity
import java.time.Instant

/** Testes do [AlertRepositoryImpl] contra um servidor HTTP local (MockWebServer). */
class AlertRepositoryTest {

    private val server = MockWebServer()
    private lateinit var repository: AlertRepository

    @Before
    fun setUp() {
        server.start()
        repository = AlertRepositoryImpl(
            createApiService(server.url("/").toString(), tokenProvider = { "t" }, logRequests = false),
        )
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun convertsAlertsToDomain() = runTest {
        server.enqueue(MockResponse().setBody("[$ONE_ALERT]"))

        val alert = (repository.alerts() as ApiResult.Success).data.single()

        assertEquals("Sobreiro Velho", alert.hiveName)
        assertEquals(AlertType.WASP, alert.type)
        assertEquals(Severity.DANGER, alert.severity)
        assertEquals(Instant.parse("2026-12-14T09:30:00Z"), alert.timestamp)
        assertEquals(false, alert.read)
        assertEquals("/api/alerts", server.takeRequest().path)
    }

    @Test
    fun marksAnAlertAsRead() = runTest {
        server.enqueue(MockResponse().setBody(ONE_ALERT.replace("\"read\":false", "\"read\":true")))

        val alert = (repository.markAsRead(7) as ApiResult.Success).data

        assertEquals(true, alert.read)
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/alerts/7/read", request.path)
    }

    @Test
    fun apiErrorArrivesClassified() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Failure(ApiError.NotFound), repository.markAsRead(7))
    }

    private companion object {
        const val ONE_ALERT = """{"id":7,"hiveId":2,"hiveName":"Sobreiro Velho","type":"wasp",
            "severity":"danger","message":"Vespa asiática detetada.","timestamp":"2026-12-14T09:30:00Z",
            "read":false}"""
    }
}
