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

    private val servidor = MockWebServer()
    private lateinit var repositorio: AlertRepository

    @Before
    fun preparar() {
        servidor.start()
        repositorio = AlertRepositoryImpl(
            createApiService(servidor.url("/").toString(), tokenProvider = { "t" }, registarPedidos = false),
        )
    }

    @After
    fun terminar() = servidor.shutdown()

    @Test
    fun converteOsAlertasParaODominio() = runTest {
        servidor.enqueue(MockResponse().setBody("[$UM_ALERTA]"))

        val alerta = (repositorio.alertas() as ApiResult.Sucesso).dados.single()

        assertEquals("Sobreiro Velho", alerta.hiveName)
        assertEquals(AlertType.WASP, alerta.type)
        assertEquals(Severity.DANGER, alerta.severity)
        assertEquals(Instant.parse("2026-12-14T09:30:00Z"), alerta.timestamp)
        assertEquals(false, alerta.read)
        assertEquals("/api/alerts", servidor.takeRequest().path)
    }

    @Test
    fun marcaUmAlertaComoLido() = runTest {
        servidor.enqueue(MockResponse().setBody(UM_ALERTA.replace("\"read\":false", "\"read\":true")))

        val alerta = (repositorio.marcarComoLido(7) as ApiResult.Sucesso).dados

        assertEquals(true, alerta.read)
        val pedido = servidor.takeRequest()
        assertEquals("PATCH", pedido.method)
        assertEquals("/api/alerts/7/read", pedido.path)
    }

    @Test
    fun umErroDaApiChegaClassificado() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Falha(ApiError.NaoEncontrado), repositorio.marcarComoLido(7))
    }

    private companion object {
        const val UM_ALERTA = """{"id":7,"hiveId":2,"hiveName":"Sobreiro Velho","type":"wasp",
            "severity":"danger","message":"Vespa asiática detetada.","timestamp":"2026-12-14T09:30:00Z",
            "read":false}"""
    }
}
