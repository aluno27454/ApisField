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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pt.uptomar.dam2026.apisfield.data.local.VisitDao
import pt.uptomar.dam2026.apisfield.data.local.VisitEntity
import pt.uptomar.dam2026.apisfield.data.local.VisitPhotoEntity
import pt.uptomar.dam2026.apisfield.data.local.VisitWithPhotos
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.GeoPoint
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import pt.uptomar.dam2026.apisfield.photoStore
import pt.uptomar.dam2026.apisfield.visit
import java.io.File
import java.time.Instant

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
        override suspend fun find(localId: Long) = rows.value.find { it.visit.localId == localId }?.visit
        override suspend fun deleteOtherCopies(serverId: Int, localId: Long) =
            rows.update { list -> list.filter { it.visit.serverId != serverId || it.visit.localId == localId } }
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
        override suspend fun updatePhoto(photo: VisitPhotoEntity) = change(photo.visitLocalId) { visit ->
            visit.copy(photos = visit.photos.map { if (it.id == photo.id) photo else it })
        }
        override suspend fun photoPaths() =
            rows.value.flatMap { it.photos }.filter { !it.isRemoved && it.filePath != "" }.map { it.filePath }

        private fun change(localId: Long, transform: (VisitWithPhotos) -> VisitWithPhotos) =
            rows.update { list -> list.map { if (it.visit.localId == localId) transform(it) else it } }
    }

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val dao = FakeVisitDao()
    private lateinit var photos: PhotoStore
    private lateinit var repository: VisitRepository

    @Before
    fun setUp() {
        server.start()
        photos = photoStore(folder.root)
        repository = VisitRepositoryImpl(
            createApiService(server.url("/").toString(), tokenProvider = { "t" }, logRequests = false),
            dao,
            photos,
            currentUserId = { 2 },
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

    // ---- Gravar (issue #12) ----

    private val input = VisitInput(
        hiveId = 2,
        hiveName = "Sobreiro Velho",
        date = Instant.parse("2026-12-20T09:00:00Z"),
        queenSeen = true,
        broodLevel = BroodLevel.MEDIA,
        temperament = Temperament.NERVOSA,
        treatment = null,
        notes = "Nova",
        location = null,
        photos = emptyList(),
    )

    @Test
    fun newVisitIsSavedOnThePhoneAndSentToTheApi() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9, date = "2026-12-20T09:00:00Z", notes = "Nova")))

        val result = repository.save(null, input)

        assertTrue(result is SaveResult.Sent)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/hives/2/visits", request.path)
        val body = request.body.readUtf8()
        assertTrue(body, body.contains("\"date\":\"2026-12-20T09:00:00Z\""))
        assertTrue(body, body.contains("\"broodLevel\":\"media\""))
        assertTrue(body, body.contains("\"temperament\":\"nervosa\""))
        val saved = repository.visit(result.localId).first()!!
        assertEquals(9, saved.id)
        assertEquals(SyncState.SINCRONIZADO, saved.syncState)
        assertEquals("Nova", saved.notes)
    }

    @Test
    fun withoutConnectionTheVisitStaysPendingOnThePhone() = runTest {
        server.shutdown()

        val result = repository.save(null, input)

        assertEquals(SaveResult.Pending(result.localId, ApiError.NoConnection), result)
        val saved = repository.visit(result.localId).first()!!
        assertNull(saved.id)
        assertEquals(SyncState.PENDENTE, saved.syncState)
        assertEquals("Sobreiro Velho", saved.hiveName)
        assertEquals(2, saved.authorId)
    }

    @Test
    fun serverErrorAlsoLeavesTheVisitPending() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = repository.save(null, input)

        assertEquals(SaveResult.Pending(result.localId, ApiError.Server(500)), result)
        assertEquals(SyncState.PENDENTE, repository.visit(result.localId).first()!!.syncState)
    }

    @Test
    fun visitRejectedByTheApiIsMarkedWithError() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"errors":{"Notes":["Demasiado longas."]}}"""))

        val result = repository.save(null, input)

        assertEquals(
            SaveResult.Rejected(result.localId, ApiError.Validation(mapOf("notes" to listOf("Demasiado longas.")))),
            result,
        )
        assertEquals(SyncState.ERRO, repository.visit(result.localId).first()!!.syncState)
    }

    @Test
    fun savingAgainUpdatesTheSameVisit() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val first = repository.save(null, input)
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))

        val second = repository.save(first.localId, input.copy(notes = "Corrigida"))

        assertEquals(SaveResult.Sent(first.localId), second)
        assertEquals(listOf(first.localId), repository.visits.first().map { it.localId })
        server.takeRequest()
        assertEquals("/api/hives/2/visits", server.takeRequest().path)
    }

    @Test
    fun editingASentVisitSendsTheChangesToTheApi() = runTest {
        load(visitJson(7))
        server.takeRequest()
        val localId = repository.visits.first().single().localId!!
        server.enqueue(MockResponse().setBody(visitJson(7, notes = "Editada")))

        val result = repository.save(localId, input.copy(notes = "Editada"))

        assertEquals(SaveResult.Sent(localId), result)
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/visits/7", request.path)
        assertEquals("Editada", repository.visit(localId).first()!!.notes)
    }

    @Test
    fun editingASentVisitWithoutConnectionKeepsItsApiId() = runTest {
        load(visitJson(7))
        val localId = repository.visits.first().single().localId!!
        server.enqueue(MockResponse().setResponseCode(503))

        repository.save(localId, input.copy(notes = "Editada"))

        val saved = repository.visit(localId).first()!!
        assertEquals(7, saved.id)
        assertEquals("Editada", saved.notes)
        assertEquals(SyncState.PENDENTE, saved.syncState)
    }

    @Test
    fun listThatArrivedWhileSendingDoesNotLeaveACopy() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val pending = repository.save(null, input)
        // A API já tem a visita (o envio chegou lá, mas a resposta perdeu-se) e a lista trouxe-a.
        load(visitJson(9))
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))

        repository.save(pending.localId, input)

        assertEquals(listOf(pending.localId), repository.visits.first().map { it.localId })
    }

    // ---- Localização (issue #16) ----

    @Test
    fun locationIsSavedOnThePhoneAndSentToTheApi() = runTest {
        server.shutdown()
        val result = repository.save(null, input.copy(location = GeoPoint(39.6036, -8.4091)))

        val saved = repository.visit(result.localId).first()!!
        assertEquals(39.6036, saved.latitude!!, 0.0)
        assertEquals(-8.4091, saved.longitude!!, 0.0)
    }

    @Test
    fun locationGoesInTheRequest() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))

        repository.save(null, input.copy(location = GeoPoint(39.6036, -8.4091)))

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("\"latitude\":39.6036,\"longitude\":-8.4091"))
    }

    @Test
    fun editingWithoutLocationKeepsTheOneOfTheVisit() = runTest {
        server.shutdown()
        val first = repository.save(null, input.copy(location = GeoPoint(39.6036, -8.4091)))

        repository.save(first.localId, input.copy(notes = "Outra", location = null))

        val saved = repository.visit(first.localId).first()!!
        assertEquals("Outra", saved.notes)
        assertEquals(39.6036, saved.latitude!!, 0.0)
        assertEquals(-8.4091, saved.longitude!!, 0.0)
    }

    @Test
    fun movingTheVisitToAnotherHiveDropsTheOldLocation() = runTest {
        server.shutdown()
        val first = repository.save(null, input.copy(location = GeoPoint(39.6036, -8.4091)))

        repository.save(first.localId, input.copy(hiveId = 5, location = null))

        assertNull(repository.visit(first.localId).first()!!.latitude)
    }

    // ---- Fotografias (issue #14) ----

    /** Uma fotografia acabada de tirar no formulário. */
    private fun newPhoto(content: String = "foto"): VisitPhoto =
        VisitPhoto(null, photos.newDraft().apply { writeText(content) }.path, null)

    /** Ficheiros das fotografias gravadas. */
    private fun savedFiles(): List<File> = File(folder.root, "gravadas").listFiles().orEmpty().toList()

    private fun created(id: Int) = MockResponse().setResponseCode(201).setBody("""{"id":$id}""")

    /** A visita 9, já na API, com as fotografias 1 e 2 tiradas neste telemóvel. */
    private suspend fun sentVisitWithTwoPhotos(): Visit {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))
        server.enqueue(created(1))
        server.enqueue(created(2))
        val result = repository.save(null, input.copy(photos = listOf(newPhoto("a"), newPhoto("b"))))
        repeat(3) { server.takeRequest() }
        return repository.visit(result.localId).first()!!
    }

    @Test
    fun photosAreSentAfterTheVisit() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))
        server.enqueue(created(31))
        server.enqueue(created(32))

        val result = repository.save(null, input.copy(photos = listOf(newPhoto("a"), newPhoto("b"))))

        assertEquals("/api/hives/2/visits", server.takeRequest().path)
        for (content in listOf("a", "b")) {
            val request = server.takeRequest()
            assertEquals("/api/visits/9/photos", request.path)
            assertEquals("image/jpeg", request.getHeader("Content-Type"))
            assertEquals(content, request.body.readUtf8())
        }
        assertTrue(result is SaveResult.Sent)
        val saved = repository.visit(result.localId).first()!!
        assertEquals(listOf(31, 32), saved.photoIds)
        assertEquals(SyncState.SINCRONIZADO, saved.syncState)
        // Continuam no telemóvel, para se verem sem rede.
        assertEquals(listOf("a", "b"), saved.photos.map { File(it.filePath!!).readText() })
    }

    @Test
    fun withoutConnectionThePhotosStayWithTheVisit() = runTest {
        server.shutdown()

        val result = repository.save(null, input.copy(photos = listOf(newPhoto())))

        val saved = repository.visit(result.localId).first()!!
        assertEquals(SyncState.PENDENTE, saved.syncState)
        assertEquals(1, saved.photoCount)
        assertEquals("foto", File(saved.photos.single().filePath!!).readText())
    }

    @Test
    fun photoThatFailsLeavesTheVisitPendingAndOnlyWhatIsMissingIsSentAgain() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))
        server.enqueue(created(31))
        server.enqueue(MockResponse().setResponseCode(503))
        val first = repository.save(null, input.copy(photos = listOf(newPhoto("a"), newPhoto("b"))))
        assertEquals(SaveResult.Pending(first.localId, ApiError.Server(503)), first)
        val pending = repository.visit(first.localId).first()!!
        assertEquals(SyncState.PENDENTE, pending.syncState)
        repeat(3) { server.takeRequest() }

        // Entretanto chega a lista da API: não pode dar a visita como enviada.
        load(visitJson(9, photoIds = "31"))
        assertEquals("/api/visits", server.takeRequest().path)
        assertEquals(2, repository.visit(first.localId).first()!!.photoCount)

        server.enqueue(MockResponse().setBody(visitJson(9)))
        server.enqueue(created(32))
        val second = repository.save(first.localId, input.copy(photos = pending.photos))

        assertEquals(SaveResult.Sent(first.localId), second)
        assertEquals("PUT", server.takeRequest().method)
        assertEquals("b", server.takeRequest().body.readUtf8())
        assertEquals(listOf(31, 32), repository.visit(first.localId).first()!!.photoIds)
    }

    @Test
    fun photoRefusedByTheApiMarksTheVisitWithError() = runTest {
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"errors":{"photo":["Tem de ser JPEG."]}}"""))

        val result = repository.save(null, input.copy(photos = listOf(newPhoto())))

        assertEquals(
            SaveResult.Rejected(result.localId, ApiError.Validation(mapOf("photo" to listOf("Tem de ser JPEG.")))),
            result,
        )
        val saved = repository.visit(result.localId).first()!!
        assertEquals(SyncState.ERRO, saved.syncState)
        assertEquals(9, saved.id)
    }

    @Test
    fun removedPhotoIsDeletedInTheApiAndOnThePhone() = runTest {
        val visit = sentVisitWithTwoPhotos()
        server.enqueue(MockResponse().setBody(visitJson(9)))
        server.enqueue(MockResponse().setResponseCode(204))

        val result = repository.save(visit.localId, input.copy(photos = visit.photos.drop(1)))

        assertTrue(result is SaveResult.Sent)
        server.takeRequest()
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/photos/1", request.path)
        assertEquals(listOf(2), repository.visit(result.localId).first()!!.photoIds)
        assertEquals(listOf("b"), savedFiles().map { it.readText() })
    }

    @Test
    fun photoRemovedWithoutConnectionIsDeletedInTheApiLater() = runTest {
        val visit = sentVisitWithTwoPhotos()
        server.enqueue(MockResponse().setResponseCode(503))
        val pending = repository.save(visit.localId, input.copy(photos = visit.photos.drop(1)))

        // Já não se vê, mesmo sem a API saber.
        val hidden = repository.visit(pending.localId).first()!!
        assertEquals(listOf(2), hidden.photoIds)
        assertEquals(1, hidden.photoCount)
        server.takeRequest()

        server.enqueue(MockResponse().setBody(visitJson(9)))
        server.enqueue(MockResponse().setResponseCode(404)) // já a tinham apagado noutro telemóvel
        assertTrue(repository.save(pending.localId, input.copy(photos = hidden.photos)) is SaveResult.Sent)

        server.takeRequest()
        assertEquals("/api/photos/1", server.takeRequest().path)
        assertEquals(1, dao.photosOfVisit(pending.localId).size)
    }

    @Test
    fun photoWithoutFileDoesNotBlockTheVisit() = runTest {
        val lost = newPhoto()
        File(lost.filePath!!).delete()
        server.enqueue(MockResponse().setResponseCode(201).setBody(visitJson(9)))

        val result = repository.save(null, input.copy(photos = listOf(lost)))

        assertTrue(result is SaveResult.Sent)
        assertEquals(0, repository.visit(result.localId).first()!!.photoCount)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun deletingAVisitDeletesItsPhotoFiles() = runTest {
        val visit = sentVisitWithTwoPhotos()
        assertEquals(2, savedFiles().size)
        server.enqueue(MockResponse().setResponseCode(204))

        repository.delete(visit)

        assertTrue(savedFiles().isEmpty())
    }

    @Test
    fun refreshDeletesTheFilesOfPhotosGoneFromTheApi() = runTest {
        sentVisitWithTwoPhotos()

        load(visitJson(9, photoIds = "2"))
        assertEquals(listOf("b"), savedFiles().map { it.readText() })

        load() // a visita foi apagada noutro telemóvel
        assertTrue(savedFiles().isEmpty())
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
