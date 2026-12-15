package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.local.HiveDao
import pt.uptomar.dam2026.apisfield.data.local.HiveEntity
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Testes do [HiveRepositoryImpl] contra um servidor HTTP local (MockWebServer).
 *
 * A cache usa um [HiveDao] falso, que guarda a lista em memória: assim os testes correm na JVM,
 * sem o Room nem um dispositivo.
 */
class HiveRepositoryTest {

    /**
     * [HiveDao] em memória: guarda a última lista recebida em [colmeias].
     * Com [falhar], a gravação lança uma exceção, como o Room com o disco cheio.
     */
    private class HiveDaoFalso(inicial: List<HiveEntity> = emptyList()) : HiveDao() {
        val colmeias = MutableStateFlow(inicial)
        var falhar = false
        override fun observarTodas(): Flow<List<HiveEntity>> = colmeias
        override suspend fun apagarTodas() { colmeias.value = emptyList() }
        override suspend fun inserir(colmeias: List<HiveEntity>) {
            check(!falhar) { "disco cheio" }
            this.colmeias.value += colmeias
        }
    }

    private val servidor = MockWebServer()
    private val cache = HiveDaoFalso()
    private lateinit var repositorio: HiveRepository

    @Before
    fun preparar() {
        servidor.start()
        repositorio = HiveRepositoryImpl(
            createApiService(servidor.url("/").toString(), tokenProvider = { "t" }, registarPedidos = false),
            cache,
        )
    }

    @After
    fun terminar() = servidor.shutdown()

    @Test
    fun converteAsColmeiasParaODominio() = runTest {
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))

        val colmeias = (repositorio.colmeias() as ApiResult.Sucesso).dados

        assertEquals(listOf("Sobreiro Velho" to HiveStatus.DANGER), colmeias.map { it.name to it.status })
        assertEquals("/api/hives", servidor.takeRequest().path)
    }

    @Test
    fun pedeAsColmeiasDeUmApiarioSemMexerNaCache() = runTest {
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))
        repositorio.colmeias()
        servidor.takeRequest()
        servidor.enqueue(MockResponse().setBody("[]"))

        val doApiario = (repositorio.colmeiasDoApiario(2) as ApiResult.Sucesso).dados

        assertTrue(doApiario.isEmpty())
        assertEquals("/api/hives?apiaryId=2", servidor.takeRequest().path)
        // A cache guarda a lista completa; a de um só apiário não a pode substituir.
        assertEquals(listOf("Sobreiro Velho"), cache.colmeias.value.map { it.name })
    }

    @Test
    fun umErroDaApiChegaClassificado() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Falha(ApiError.Servidor(500)), repositorio.colmeias())
    }

    @Test
    fun pedeUmaColmeiaPeloId() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Falha(ApiError.NaoEncontrado), repositorio.colmeia(9))
        assertEquals("/api/hives/9", servidor.takeRequest().path)
    }

    @Test
    fun pedeOHistoricoEConverteOsZerosEmSemDados() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"temperature":[{"label":"Seg","date":"2026-11-23","value":34.5},
                {"label":"Ter","date":"2026-11-24","value":0}],"weight":[],"co2":[]}"""
            )
        )

        val historico = (repositorio.historico(9) as ApiResult.Sucesso).dados

        assertEquals(listOf(34.5, null), historico.temperature.map { it.value })
        assertEquals("/api/hives/9/history", servidor.takeRequest().path)
    }

    @Test
    fun guardaNaCacheALista() = runTest {
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))

        val colmeias = (repositorio.colmeias() as ApiResult.Sucesso).dados

        assertEquals(colmeias, cache.colmeias.value.map { it.toDomain() })
    }

    @Test
    fun umaListaNovaSubstituiAAntigaNaCache() = runTest {
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))
        repositorio.colmeias()
        servidor.enqueue(MockResponse().setBody("[]"))

        repositorio.colmeias()

        assertTrue(cache.colmeias.value.isEmpty())
    }

    @Test
    fun seOPedidoFalharACacheFicaComoEstava() = runTest {
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))
        repositorio.colmeias()
        servidor.enqueue(MockResponse().setResponseCode(500))

        repositorio.colmeias()

        assertEquals(listOf("Sobreiro Velho"), cache.colmeias.value.map { it.name })
    }

    @Test
    fun seAGravacaoNaCacheFalharAListaChegaNaMesma() = runTest {
        cache.falhar = true
        servidor.enqueue(MockResponse().setBody(UMA_COLMEIA))

        val resultado = repositorio.colmeias()

        assertEquals(listOf("Sobreiro Velho"), (resultado as ApiResult.Sucesso).dados.map { it.name })
    }

    private companion object {
        const val UMA_COLMEIA = """[{"id":2,"name":"Sobreiro Velho","model":"starter","status":"danger",
            "apiaryId":2,"apiaryName":"Apiário de Paialvo",
            "location":{"latitude":39.5,"longitude":-8.4,"label":"Asseiceira"},
            "sensors":{"tempInterior":35.1,"tempExterior":13.8,"humidity":58,"weight":41.7,"co2":null,
            "battery":67,"signal":55,"waspDetected":true},
            "lastUpdate":"2026-11-24T10:00:00Z","ownerId":2}]"""
    }
}
