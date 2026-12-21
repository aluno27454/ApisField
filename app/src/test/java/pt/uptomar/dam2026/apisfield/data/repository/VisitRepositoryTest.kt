package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pt.uptomar.dam2026.apisfield.data.local.VisitDao
import pt.uptomar.dam2026.apisfield.data.local.VisitEntity
import pt.uptomar.dam2026.apisfield.data.local.VisitPhotoEntity
import pt.uptomar.dam2026.apisfield.data.local.VisitWithPhotos
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.visit

/**
 * Testes do [VisitRepositoryImpl] contra um servidor HTTP local (MockWebServer).
 *
 * As visitas do telemóvel estão num [VisitDao] em memória, por isso os testes correm na JVM. A
 * junção com as da API é o código real do DAO ([VisitDao.replaceSynced]).
 */
class VisitRepositoryTest {

    private class FakeVisitDao : VisitDao {
        private val rows = MutableStateFlow<List<VisitWithPhotos>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<VisitWithPhotos>> =
            rows.map { list -> list.sortedByDescending { it.visit.date } }
        override fun observe(localId: Long) = rows.map { list -> list.find { it.visit.localId == localId } }
        override suspend fun withServerId() = rows.value.filter { it.visit.serverId != null }
        override suspend fun byState(state: SyncState) = rows.value.filter { it.visit.syncState == state }
        override suspend fun countExcept(state: SyncState) = rows.value.count { it.visit.syncState != state }
        override suspend fun photosOfVisit(visitLocalId: Long) =
            rows.value.single { it.visit.localId == visitLocalId }.photos

        override suspend fun insert(visit: VisitEntity): Long {
            val id = nextId++
            rows.update { it + VisitWithPhotos(visit.copy(localId = id), emptyList()) }
            return id
        }
        override suspend fun update(visit: VisitEntity) = change(visit.localId) { it.copy(visit = visit) }
        override suspend fun delete(visit: VisitEntity) =
            rows.update { list -> list.filter { it.visit.localId != visit.localId } }
        override suspend fun insertPhoto(photo: VisitPhotoEntity): Long {
            val id = nextId++
            change(photo.visitLocalId) { it.copy(photos = it.photos + photo.copy(id = id)) }
            return id
        }
        override suspend fun deletePhoto(photo: VisitPhotoEntity) =
            change(photo.visitLocalId) { it.copy(photos = it.photos - photo) }

        private fun change(localId: Long, transform: (VisitWithPhotos) -> VisitWithPhotos) =
            rows.update { list -> list.map { if (it.visit.localId == localId) transform(it) else it } }
    }

    private val server = MockWebServer()
    private val dao = FakeVisitDao()
    private lateinit var repository: VisitRepository

    @Before
    fun setUp() {
        server.start()
        repository = VisitRepositoryImpl(
            createApiService(server.url("/").toString(), tokenProvider = { "t" }, logRequests = false),
            dao,
        )
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun savesTheVisitsFromTheApi() = runTest {
        load(visitJson(7, photoIds = "4,5"))

        val visit = repository.visits.first().single()
        assertEquals(7, visit.id)
        assertEquals("Sobreiro Velho", visit.hiveName)
        assertEquals(listOf(4, 5), visit.photoIds)
        assertEquals(2, visit.photoCount)
        assertEquals(SyncState.SINCRONIZADO, visit.syncState)
        assertEquals("/api/visits", server.takeRequest().path)
    }

    @Test
    fun joinsApiVisitsWithUnsentOnesFromNewestToOldest() = runTest {
        dao.insert(visit(id = null).toEntity()) // 14 de dezembro
        load(visitJson(8, date = "2026-12-16T09:00:00Z"), visitJson(7, date = "2026-12-10T09:00:00Z"))

        assertEquals(listOf(8, null, 7), repository.visits.first().map { it.id })
    }

    @Test
    fun refreshRemovesWhatIsGoneFromTheApiAndKeepsLocalIds() = runTest {
        load(visitJson(7), visitJson(8))
        val localId = repository.visits.first().first { it.id == 8 }.localId

        load(visitJson(8, notes = "Alterada"))

        val visit = repository.visits.first().single()
        assertEquals(localId, visit.localId)
        assertEquals("Alterada", visit.notes)
    }

    @Test
    fun refreshDoesNotOverwriteChangesStillToBeSent() = runTest {
        // Visita que existe na API, mas foi alterada no telemóvel e ainda não seguiu (issue #12).
        dao.insert(visit(id = 7, notes = "Do telemóvel").copy(syncState = SyncState.PENDENTE).toEntity())

        load(visitJson(7, notes = "Da API"))

        assertEquals("Do telemóvel", repository.visits.first().single().notes)
    }

    @Test
    fun keepsTheSavedVisitsWithoutConnection() = runTest {
        load(visitJson(7))
        server.shutdown()

        assertEquals(ApiResult.Failure(ApiError.NoConnection), repository.refresh())

        assertEquals(1, repository.visits.first().size)
    }

    @Test
    fun deletesASentVisitInTheApiAndOnThePhone() = runTest {
        load(visitJson(7))
        server.takeRequest()
        server.enqueue(MockResponse().setResponseCode(204))

        assertEquals(ApiResult.Success(Unit), repository.delete(repository.visits.first().single()))

        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/visits/7", request.path)
        assertTrue(repository.visits.first().isEmpty())
    }

    @Test
    fun deletesAnUnsentVisitWithoutCallingTheApi() = runTest {
        val localId = dao.insert(visit(id = null).toEntity())

        assertEquals(ApiResult.Success(Unit), repository.delete(repository.visits.first().single()))

        assertNull(repository.visit(localId).first())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun keepsTheVisitWhenTheApiFailsToDeleteIt() = runTest {
        load(visitJson(7))
        server.enqueue(MockResponse().setResponseCode(500))

        assertEquals(ApiResult.Failure(ApiError.Server(500)), repository.delete(repository.visits.first().single()))

        assertEquals(1, repository.visits.first().size)
    }

    @Test
    fun deletingAVisitAlreadyGoneFromTheApiRemovesItFromThePhone() = runTest {
        load(visitJson(7))
        server.enqueue(MockResponse().setResponseCode(404))

        assertEquals(ApiResult.Success(Unit), repository.delete(repository.visits.first().single()))

        assertTrue(repository.visits.first().isEmpty())
    }

    @Test
    fun staleListDoesNotBringBackADeletedVisit() = runTest {
        load(visitJson(7))
        server.enqueue(MockResponse().setResponseCode(204))
        repository.delete(repository.visits.first().single())

        // Resposta gerada pela API antes de receber o DELETE.
        load(visitJson(7))

        assertTrue(repository.visits.first().isEmpty())
    }

    /** Atualiza o repositório com as visitas [json]. */
    private suspend fun load(vararg json: String) {
        server.enqueue(MockResponse().setBody(json.joinToString(prefix = "[", postfix = "]")))
        assertEquals(ApiResult.Success(Unit), repository.refresh())
    }

    private fun visitJson(id: Int, date: String = "2026-12-12T09:00:00Z", notes: String = "", photoIds: String = "") =
        """{"id":$id,"hiveId":2,"hiveName":"Sobreiro Velho","date":"$date","queenSeen":true,
            "broodLevel":"media","temperament":"nervosa","treatment":null,"notes":"$notes",
            "latitude":null,"longitude":null,"photoIds":[$photoIds],"authorId":2}"""
}
