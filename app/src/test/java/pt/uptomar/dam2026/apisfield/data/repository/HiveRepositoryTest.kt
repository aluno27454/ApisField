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
import pt.uptomar.dam2026.apisfield.domain.model.HiveInput
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus

/**
 * Testes do [HiveRepositoryImpl] contra um servidor HTTP local (MockWebServer).
 *
 * A cache usa um [HiveDao] falso, que guarda a lista em memória: assim os testes correm na JVM,
 * sem o Room nem um dispositivo.
 */
class HiveRepositoryTest {

    /**
     * [HiveDao] em memória: guarda a última lista recebida em [hives].
     * Com [shouldFail], a gravação lança uma exceção, como o Room com o disco cheio.
     */
    private class FakeHiveDao(initial: List<HiveEntity> = emptyList()) : HiveDao() {
        val hives = MutableStateFlow(initial)
        var shouldFail = false
        override fun observeAll(): Flow<List<HiveEntity>> = hives
        override suspend fun count(): Int = hives.value.size
        override suspend fun deleteAll() { hives.value = emptyList() }
        override suspend fun insert(hives: List<HiveEntity>) {
            check(!shouldFail) { "disco cheio" }
            this.hives.value += hives
        }
        override suspend fun upsert(hive: HiveEntity) {
            check(!shouldFail) { "disco cheio" }
            hives.value = hives.value.filter { it.id != hive.id } + hive
        }
        override suspend fun deleteById(id: Int) {
            check(!shouldFail) { "disco cheio" }
            hives.value = hives.value.filter { it.id != id }
        }
    }

    private val server = MockWebServer()
    private val cache = FakeHiveDao()
    private lateinit var repository: HiveRepository

    @Before
    fun setUp() {
        server.start()
        repository = HiveRepositoryImpl(
            createApiService(server.url("/").toString(), tokenProvider = { "t" }, logRequests = false),
            cache,
        )
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun convertsHivesToDomain() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE))

        val hives = (repository.hives() as ApiResult.Success).data

        assertEquals(listOf("Sobreiro Velho" to HiveStatus.DANGER), hives.map { it.name to it.status })
        assertEquals("/api/hives", server.takeRequest().path)
    }

    @Test
    fun requestsHivesOfAnApiaryWithoutTouchingTheCache() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE))
        repository.hives()
        server.takeRequest()
        server.enqueue(MockResponse().setBody("[]"))

        val ofApiary = (repository.hivesOfApiary(2) as ApiResult.Success).data

        assertTrue(ofApiary.isEmpty())
        assertEquals("/api/hives?apiaryId=2", server.takeRequest().path)
        // A cache guarda a lista completa; a de um só apiário não a pode substituir.
        assertEquals(listOf("Sobreiro Velho"), cache.hives.value.map { it.name })
    }

    @Test
    fun apiErrorArrivesClassified() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), repository.hives())
    }

    @Test
    fun requestsAHiveById() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Failure(ApiError.NotFound), repository.hive(9))
        assertEquals("/api/hives/9", server.takeRequest().path)
    }

    @Test
    fun requestsTheHistoryAndConvertsZerosToNoData() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"temperature":[{"label":"Seg","date":"2026-11-23","value":34.5},
                {"label":"Ter","date":"2026-11-24","value":0}],"weight":[],"co2":[]}"""
            )
        )

        val history = (repository.history(9) as ApiResult.Success).data

        assertEquals(listOf(34.5, null), history.temperature.map { it.value })
        assertEquals("/api/hives/9/history", server.takeRequest().path)
    }

    @Test
    fun savesTheListInTheCache() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE))

        val hives = (repository.hives() as ApiResult.Success).data

        assertEquals(hives, cache.hives.value.map { it.toDomain() })
    }

    @Test
    fun newListReplacesTheOldOneInTheCache() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE))
        repository.hives()
        server.enqueue(MockResponse().setBody("[]"))

        repository.hives()

        assertTrue(cache.hives.value.isEmpty())
    }

    @Test
    fun cacheIsUntouchedWhenTheRequestFails() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE))
        repository.hives()
        server.enqueue(MockResponse().setResponseCode(500))

        repository.hives()

        assertEquals(listOf("Sobreiro Velho"), cache.hives.value.map { it.name })
    }

    @Test
    fun listStillArrivesWhenCacheWriteFails() = runTest {
        cache.shouldFail = true
        server.enqueue(MockResponse().setBody(ONE_HIVE))

        val result = repository.hives()

        assertEquals(listOf("Sobreiro Velho"), (result as ApiResult.Success).data.map { it.name })
    }

    // ---- Criar, alterar e apagar ----

    @Test
    fun createSendsTheFormWithPost() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(ONE_HIVE.trim('[', ']')))

        val result = repository.create(INPUT)

        assertEquals("Sobreiro Velho", (result as ApiResult.Success).data.name)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/hives", request.path)
        assertEquals(INPUT_JSON, request.body.readUtf8())
    }

    @Test
    fun updateSendsTheFormWithPut() = runTest {
        server.enqueue(MockResponse().setBody(ONE_HIVE.trim('[', ']')))

        repository.update(2, INPUT)

        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/hives/2", request.path)
        assertEquals(INPUT_JSON, request.body.readUtf8())
    }

    @Test
    fun deleteWithoutBody() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), repository.delete(2))
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/hives/2", request.path)
    }

    // ---- A cache depois de criar, alterar e apagar ----

    /** Põe na cache a lista da API com a colmeia 2, "Sobreiro Velho", no apiário de Paialvo. */
    private suspend fun fillCache() {
        server.enqueue(MockResponse().setBody(ONE_HIVE))
        repository.hives()
        server.takeRequest()
    }

    private fun cachedNames() = cache.hives.value.map { it.name }.sorted()

    @Test
    fun createdHiveIsAddedToTheCache() = runTest {
        fillCache()
        server.enqueue(MockResponse().setResponseCode(201).setBody(NEW_HIVE))

        repository.create(INPUT)

        // O formulário das visitas lê a cache: a colmeia nova tem de lá estar logo.
        assertEquals(listOf("Rosmaninho", "Sobreiro Velho"), cachedNames())
    }

    @Test
    fun createDoesNotFillAnEmptyCache() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(NEW_HIVE))

        repository.create(INPUT)

        // Vazia quer dizer que a lista ainda não foi pedida. Com só esta colmeia, parecia a lista toda.
        assertTrue(cache.hives.value.isEmpty())
    }

    @Test
    fun updatedHiveReplacesTheOldOneInTheCache() = runTest {
        fillCache()
        server.enqueue(MockResponse().setBody(ONE_HIVE.trim('[', ']').replace("Sobreiro Velho", "Sobreiro Novo")))

        repository.update(2, INPUT)

        assertEquals(listOf("Sobreiro Novo"), cachedNames())
    }

    @Test
    fun deletedHiveLeavesTheCache() = runTest {
        fillCache()
        server.enqueue(MockResponse().setResponseCode(204))

        repository.delete(2)

        assertTrue(cache.hives.value.isEmpty())
    }

    @Test
    fun hiveAlreadyGoneFromTheApiAlsoLeavesTheCache() = runTest {
        fillCache()
        server.enqueue(MockResponse().setResponseCode(404))

        repository.delete(2)

        // O formulário conta-a como apagada; a cache tem de concordar.
        assertTrue(cache.hives.value.isEmpty())
    }

    @Test
    fun cacheIsUntouchedWhenTheApiRefusesTheChange() = runTest {
        fillCache()
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"errors":{"Name":["Nome inválido."]}}"""))

        repository.update(2, INPUT)

        assertEquals(listOf("Sobreiro Velho"), cachedNames())
    }

    @Test
    fun changeStillArrivesWhenCacheWriteFails() = runTest {
        fillCache()
        cache.shouldFail = true
        server.enqueue(MockResponse().setResponseCode(201).setBody(NEW_HIVE))

        val result = repository.create(INPUT)

        // A colmeia ficou criada na API: o formulário tem de saber, mesmo sem a cache.
        assertEquals("Rosmaninho", (result as ApiResult.Success).data.name)
    }

    @Test
    fun apiaryOfAnotherOwnerIsAValidationError() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(400)
                .setBody("""{"errors":{"ApiaryId":["O apiário não existe ou não é teu."]}}""")
        )

        val error = (repository.update(2, INPUT) as ApiResult.Failure).error

        assertEquals(listOf("O apiário não existe ou não é teu."), (error as ApiError.Validation).errors["apiaryId"])
    }

    private companion object {
        val INPUT = HiveInput(name = "Rosmaninho", model = HiveModel.PRO, apiaryId = 3)
        const val INPUT_JSON = """{"name":"Rosmaninho","model":"pro","apiaryId":3}"""

        const val ONE_HIVE = """[{"id":2,"name":"Sobreiro Velho","model":"starter","status":"danger",
            "apiaryId":2,"apiaryName":"Apiário de Paialvo",
            "location":{"latitude":39.5,"longitude":-8.4,"label":"Asseiceira"},
            "sensors":{"tempInterior":35.1,"tempExterior":13.8,"humidity":58,"weight":41.7,"co2":null,
            "battery":67,"signal":55,"waspDetected":true},
            "lastUpdate":"2026-11-24T10:00:00Z","ownerId":2}]"""

        /** A colmeia que a API devolve depois de criar [INPUT]. */
        val NEW_HIVE = ONE_HIVE.trim('[', ']').replace("\"id\":2", "\"id\":7").replace("Sobreiro Velho", "Rosmaninho")
    }
}
