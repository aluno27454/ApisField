package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import pt.uptomar.dam2026.apisfield.domain.model.ApiaryInput
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Testes do [ApiaryRepositoryImpl] contra um servidor HTTP local (MockWebServer).
 *
 * Como no HiveRepositoryTest, a cache é um [ApiaryDao] falso em memória, para correr na JVM.
 */
class ApiaryRepositoryTest {

    /**
     * [ApiaryDao] em memória: guarda a última lista recebida em [apiaries].
     * Com [shouldFail], a gravação lança uma exceção, como o Room com o disco cheio.
     */
    private class FakeApiaryDao : ApiaryDao() {
        val apiaries = MutableStateFlow(emptyList<ApiaryEntity>())
        var shouldFail = false
        override fun observeAll(): Flow<List<ApiaryEntity>> = apiaries
        override suspend fun deleteAll() { apiaries.value = emptyList() }
        override suspend fun insert(apiaries: List<ApiaryEntity>) {
            check(!shouldFail) { "disco cheio" }
            this.apiaries.value += apiaries
        }
    }

    private val server = MockWebServer()
    private val cache = FakeApiaryDao()
    private lateinit var repository: ApiaryRepository

    @Before
    fun setUp() {
        server.start()
        repository = ApiaryRepositoryImpl(
            createApiService(server.url("/").toString(), tokenProvider = { "t" }, logRequests = false),
            cache,
        )
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun convertsApiariesToDomain() = runTest {
        server.enqueue(MockResponse().setBody(TWO_APIARIES))

        val apiaries = (repository.apiaries() as ApiResult.Success).data

        val paialvo = apiaries.first()
        assertEquals("Apiário de Paialvo", paialvo.name)
        assertEquals("Paialvo", paialvo.label)
        assertEquals(39.5718, paialvo.latitude, 0.0)
        assertEquals(2, paialvo.hiveCount)
        assertEquals(HiveStatus.DANGER, paialvo.status)
        assertEquals("/api/apiaries", server.takeRequest().path)
    }

    @Test
    fun apiaryWithoutHivesHasNoStatus() = runTest {
        server.enqueue(MockResponse().setBody(TWO_APIARIES))

        val empty = (repository.apiaries() as ApiResult.Success).data.last()

        assertEquals(0, empty.hiveCount)
        assertNull(empty.status)
    }

    @Test
    fun savesTheListInTheCache() = runTest {
        server.enqueue(MockResponse().setBody(TWO_APIARIES))

        val apiaries = (repository.apiaries() as ApiResult.Success).data

        assertEquals(apiaries, cache.apiaries.value.map { it.toDomain() })
    }

    @Test
    fun savedListIsReadableWithoutConnection() = runTest {
        server.enqueue(MockResponse().setBody(TWO_APIARIES))
        val apiaries = (repository.apiaries() as ApiResult.Success).data

        // O painel lê-a quando não há rede.
        assertEquals(apiaries, repository.cachedApiaries.first())
    }

    @Test
    fun cacheIsUntouchedWhenTheRequestFails() = runTest {
        server.enqueue(MockResponse().setBody(TWO_APIARIES))
        repository.apiaries()
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), repository.apiaries())
        assertEquals(2, cache.apiaries.value.size)
    }

    @Test
    fun listStillArrivesWhenCacheWriteFails() = runTest {
        cache.shouldFail = true
        server.enqueue(MockResponse().setBody(TWO_APIARIES))

        val result = repository.apiaries()

        assertEquals(2, (result as ApiResult.Success).data.size)
    }

    @Test
    fun requestsOneApiary() = runTest {
        server.enqueue(MockResponse().setBody(ONE_APIARY))

        val apiary = (repository.apiary(4) as ApiResult.Success).data

        assertEquals("Apiário Novo", apiary.name)
        assertEquals("/api/apiaries/4", server.takeRequest().path)
    }

    @Test
    fun createSendsTheFormWithPost() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(ONE_APIARY))

        val result = repository.create(INPUT)

        assertEquals(4, (result as ApiResult.Success).data.id)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/apiaries", request.path)
        assertEquals(INPUT_JSON, request.body.readUtf8())
    }

    @Test
    fun updateSendsTheFormWithPut() = runTest {
        server.enqueue(MockResponse().setBody(ONE_APIARY))

        repository.update(4, INPUT)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/apiaries/4", request.path)
        assertEquals(INPUT_JSON, request.body.readUtf8())
    }

    @Test
    fun deleteWithoutBody() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), repository.delete(4))
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/apiaries/4", request.path)
    }

    @Test
    fun deleteOfApiaryWithHivesIsAConflict() = runTest {
        server.enqueue(MockResponse().setResponseCode(409))

        assertEquals(ApiResult.Failure(ApiError.Conflict), repository.delete(4))
    }

    private companion object {
        val INPUT = ApiaryInput(name = "Apiário Novo", label = "", latitude = 39.6, longitude = -8.4)
        const val INPUT_JSON = """{"name":"Apiário Novo","label":"","latitude":39.6,"longitude":-8.4}"""
        const val ONE_APIARY = """{"id":4,"name":"Apiário Novo","label":"","latitude":39.6,"longitude":-8.4,
             "ownerId":2,"hiveCount":0,"status":null}"""

        const val TWO_APIARIES = """[
            {"id":2,"name":"Apiário de Paialvo","label":"Paialvo","latitude":39.5718,"longitude":-8.4689,
             "ownerId":2,"hiveCount":2,"status":"danger"},
            {"id":4,"name":"Apiário Novo","label":"","latitude":39.6,"longitude":-8.4,
             "ownerId":2,"hiveCount":0,"status":null}]"""
    }
}
