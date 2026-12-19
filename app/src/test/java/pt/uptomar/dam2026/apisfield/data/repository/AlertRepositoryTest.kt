package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        server.enqueue(MockResponse().setBody("[${alertJson(7)}]"))

        val alert = (repository.refresh() as ApiResult.Success).data.single()

        assertEquals("Sobreiro Velho", alert.hiveName)
        assertEquals(AlertType.WASP, alert.type)
        assertEquals(Severity.DANGER, alert.severity)
        assertEquals(Instant.parse("2026-12-14T09:30:00Z"), alert.timestamp)
        assertEquals(false, alert.read)
        assertEquals("/api/alerts", server.takeRequest().path)
    }

    @Test
    fun marksAnAlertAsRead() = runTest {
        load(alertJson(7), alertJson(8))
        server.enqueue(MockResponse().setBody(alertJson(7, read = true)))

        assertEquals(ApiResult.Success(Unit), repository.markAsRead(7))

        assertEquals(listOf(8), unreadIds())
        assertEquals(1, repository.unreadCount.first())
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/alerts/7/read", request.path)
    }

    @Test
    fun appearsAsReadBeforeTheApiAnswers() = runTest {
        load(alertJson(7))

        // O servidor ainda não tem resposta: o detalhe da colmeia abre logo por cima, sem esperar.
        val request = async(start = CoroutineStart.UNDISPATCHED) { repository.markAsRead(7) }
        server.takeRequest()

        assertTrue(unreadIds().isEmpty())
        assertFalse(request.isCompleted)
        server.enqueue(MockResponse().setBody(alertJson(7, read = true)))
        assertEquals(ApiResult.Success(Unit), request.await())
    }

    @Test
    fun staleListDoesNotBringBackAnAlertAlreadyRead() = runTest {
        load(alertJson(7))
        server.enqueue(MockResponse().setBody(alertJson(7, read = true)))
        repository.markAsRead(7)

        // Resposta gerada pela API antes de receber o PATCH (reparo da revisão do #58).
        server.enqueue(MockResponse().setBody("[${alertJson(7, read = false)}]"))
        val list = (repository.refresh() as ApiResult.Success).data

        assertTrue(list.single().read)
        assertTrue(unreadIds().isEmpty())
    }

    @Test
    fun goesBackToUnreadWhenMarkingFails() = runTest {
        load(alertJson(7))
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), repository.markAsRead(7))

        assertEquals(listOf(7), unreadIds())
    }

    @Test
    fun marksAllAlertsAsRead() = runTest {
        load(alertJson(7), alertJson(8))
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), repository.markAllAsRead())

        assertEquals(0, repository.unreadCount.first())
        val request = server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("/api/alerts/read-all", request.path)
    }

    @Test
    fun whenMarkAllFailsOnlyTheAlertsItMarkedGoBackToUnread() = runTest {
        load(alertJson(7), alertJson(8))
        server.enqueue(MockResponse().setBody(alertJson(7, read = true)))
        repository.markAsRead(7)
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), repository.markAllAsRead())

        assertEquals(listOf(8), unreadIds())
    }

    @Test
    fun clearForgetsTheAlertsOfThePreviousUser() = runTest {
        load(alertJson(7))

        repository.clear()

        assertNull(withTimeoutOrNull(1_000) { repository.unreadCount.first() })
    }

    /** Carrega [alerts] no repositório e retira esse pedido da fila do servidor. */
    private suspend fun load(vararg alerts: String) {
        server.enqueue(MockResponse().setBody(alerts.joinToString(prefix = "[", postfix = "]")))
        repository.refresh()
        server.takeRequest()
    }

    private suspend fun unreadIds() = repository.alerts.first().filter { !it.read }.map { it.id }

    @Test
    fun apiErrorArrivesClassified() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Failure(ApiError.NotFound), repository.markAsRead(7))
    }

    private companion object {
        fun alertJson(id: Int, read: Boolean = false) = """{"id":$id,"hiveId":2,"hiveName":"Sobreiro Velho","type":"wasp",
            "severity":"danger","message":"Vespa asiática detetada.","timestamp":"2026-12-14T09:30:00Z",
            "read":$read}"""
    }
}
