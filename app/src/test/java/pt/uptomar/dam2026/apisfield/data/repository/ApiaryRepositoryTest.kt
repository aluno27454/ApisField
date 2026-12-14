package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.local.ApiaryDao
import pt.uptomar.dam2026.apisfield.data.local.ApiaryEntity
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Testes do [ApiaryRepositoryImpl] contra um servidor HTTP local (MockWebServer).
 *
 * Como no HiveRepositoryTest, a cache é um [ApiaryDao] falso em memória, para correr na JVM.
 */
class ApiaryRepositoryTest {

    /**
     * [ApiaryDao] em memória: guarda a última lista recebida em [apiarios].
     * Com [falhar], a gravação lança uma exceção, como o Room com o disco cheio.
     */
    private class ApiaryDaoFalso : ApiaryDao() {
        val apiarios = MutableStateFlow(emptyList<ApiaryEntity>())
        var falhar = false
        override fun observarTodos(): Flow<List<ApiaryEntity>> = apiarios
        override suspend fun apagarTodos() { apiarios.value = emptyList() }
        override suspend fun inserir(apiarios: List<ApiaryEntity>) {
            check(!falhar) { "disco cheio" }
            this.apiarios.value += apiarios
        }
    }

    private val servidor = MockWebServer()
    private val cache = ApiaryDaoFalso()
    private lateinit var repositorio: ApiaryRepository

    @Before
    fun preparar() {
        servidor.start()
        repositorio = ApiaryRepositoryImpl(
            createApiService(servidor.url("/").toString(), tokenProvider = { "t" }, registarPedidos = false),
            cache,
        )
    }

    @After
    fun terminar() = servidor.shutdown()

    @Test
    fun converteOsApiariosParaODominio() = runTest {
        servidor.enqueue(MockResponse().setBody(DOIS_APIARIOS))

        val apiarios = (repositorio.apiarios() as ApiResult.Sucesso).dados

        val paialvo = apiarios.first()
        assertEquals("Apiário de Paialvo", paialvo.name)
        assertEquals("Paialvo", paialvo.label)
        assertEquals(39.5718, paialvo.latitude, 0.0)
        assertEquals(2, paialvo.hiveCount)
        assertEquals(HiveStatus.DANGER, paialvo.status)
        assertEquals("/api/apiaries", servidor.takeRequest().path)
    }

    @Test
    fun umApiarioSemColmeiasNaoTemEstado() = runTest {
        servidor.enqueue(MockResponse().setBody(DOIS_APIARIOS))

        val vazio = (repositorio.apiarios() as ApiResult.Sucesso).dados.last()

        assertEquals(0, vazio.hiveCount)
        assertNull(vazio.status)
    }

    @Test
    fun guardaNaCacheALista() = runTest {
        servidor.enqueue(MockResponse().setBody(DOIS_APIARIOS))

        val apiarios = (repositorio.apiarios() as ApiResult.Sucesso).dados

        assertEquals(apiarios, cache.apiarios.value.map { it.toDomain() })
    }

    @Test
    fun seOPedidoFalharACacheFicaComoEstava() = runTest {
        servidor.enqueue(MockResponse().setBody(DOIS_APIARIOS))
        repositorio.apiarios()
        servidor.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Falha(ApiError.Servidor(500)), repositorio.apiarios())
        assertEquals(2, cache.apiarios.value.size)
    }

    @Test
    fun seAGravacaoNaCacheFalharAListaChegaNaMesma() = runTest {
        cache.falhar = true
        servidor.enqueue(MockResponse().setBody(DOIS_APIARIOS))

        val resultado = repositorio.apiarios()

        assertEquals(2, (resultado as ApiResult.Sucesso).dados.size)
    }

    private companion object {
        const val DOIS_APIARIOS = """[
            {"id":2,"name":"Apiário de Paialvo","label":"Paialvo","latitude":39.5718,"longitude":-8.4689,
             "ownerId":2,"hiveCount":2,"status":"danger"},
            {"id":4,"name":"Apiário Novo","label":"","latitude":39.6,"longitude":-8.4,
             "ownerId":2,"hiveCount":0,"status":null}]"""
    }
}
