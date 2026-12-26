package pt.uptomar.dam2026.apisfield.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveLocation
import pt.uptomar.dam2026.apisfield.domain.model.HiveModel
import pt.uptomar.dam2026.apisfield.domain.model.HiveSensors
import pt.uptomar.dam2026.apisfield.domain.model.HiveStatus
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import java.time.Instant

/**
 * Testes dos DAOs com uma base de dados em memória.
 *
 * São testes instrumentados (correm num dispositivo ou emulador) porque o Room precisa do SQLite
 * do Android. A base de dados em memória é criada de novo antes de cada teste e desaparece no fim,
 * por isso os testes não dependem uns dos outros nem deixam dados no dispositivo.
 *
 * Referência: https://developer.android.com/training/data-storage/room/testing-db
 */
@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun openDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    private fun visit(
        date: String = "2026-11-20T10:00:00Z",
        syncState: SyncState = SyncState.PENDENTE,
    ) = Visit(
        id = null,
        hiveId = 3,
        hiveName = "Colmeia do Olival",
        date = Instant.parse(date),
        queenSeen = true,
        broodLevel = BroodLevel.FORTE,
        temperament = Temperament.CALMA,
        treatment = null,
        notes = "Rainha vista no quadro 4",
        latitude = 39.6,
        longitude = -8.41,
        photoIds = emptyList(),
        authorId = 7,
        syncState = syncState,
    )

    private fun hive(id: Int, name: String) = Hive(
        id = id,
        name = name,
        model = HiveModel.STARTER,
        status = HiveStatus.WARNING,
        apiaryId = 2,
        apiaryName = "Apiário do Nabão",
        location = HiveLocation(39.6, -8.4, "Apiário"),
        sensors = HiveSensors(34.5, 12.0, 60.0, 41.2, null, 15, 80, false),
        lastUpdate = Instant.parse("2026-11-13T10:57:00Z"),
        ownerId = 7,
    )

    @Test
    fun savedPendingVisitReturnsEqualWithItsLocalId() = runTest {
        val localId = db.visits().insert(visit().toEntity())

        val saved = db.visits().observeAll().first().single().toDomain()

        assertEquals(visit().copy(localId = localId), saved)
        assertNull(saved.id)
    }

    @Test
    fun onlyPendingVisitsAppearAsPending() = runTest {
        db.visits().insert(visit(syncState = SyncState.PENDENTE).toEntity())
        db.visits().insert(visit(syncState = SyncState.SINCRONIZADO).toEntity())

        val pending = db.visits().byState(SyncState.PENDENTE)

        assertEquals(1, pending.size)
        assertEquals(SyncState.PENDENTE, pending.single().visit.syncState)
    }

    @Test
    fun countExceptSyncedCountsPendingAndRejected() = runTest {
        db.visits().insert(visit(syncState = SyncState.PENDENTE).toEntity())
        db.visits().insert(visit(syncState = SyncState.ERRO).toEntity())
        db.visits().insert(visit(syncState = SyncState.SINCRONIZADO).toEntity())

        assertEquals(2, db.visits().countExcept(SyncState.SINCRONIZADO))
    }

    @Test
    fun visitUpdatedAfterBeingSentLeavesPending() = runTest {
        val localId = db.visits().insert(visit().toEntity())

        // O que a issue #18 vai fazer quando a API aceitar a visita: guardar o id e mudar o estado.
        db.visits().update(visit().copy(id = 42, localId = localId, syncState = SyncState.SINCRONIZADO).toEntity())

        assertTrue(db.visits().byState(SyncState.PENDENTE).isEmpty())
        assertEquals(42, db.visits().observeAll().first().single().visit.serverId)
    }

    @Test
    fun visitsComeFromNewestToOldest() = runTest {
        db.visits().insert(visit(date = "2026-11-01T10:00:00Z").toEntity())
        db.visits().insert(visit(date = "2026-11-20T10:00:00Z").toEntity())

        val dates = db.visits().observeAll().first().map { it.visit.date }

        assertEquals(listOf(Instant.parse("2026-11-20T10:00:00Z"), Instant.parse("2026-11-01T10:00:00Z")), dates)
    }

    @Test
    fun onlyUploadedPhotosAreInTheVisitPhotoIds() = runTest {
        val localId = db.visits().insert(visit().toEntity())
        db.visits().insertPhoto(VisitPhotoEntity(visitLocalId = localId, filePath = "fotos/a.jpg", serverId = 10))
        db.visits().insertPhoto(VisitPhotoEntity(visitLocalId = localId, filePath = "fotos/b.jpg"))

        val saved = db.visits().observeAll().first().single()

        assertEquals(2, saved.photos.size)
        assertEquals(listOf(10), saved.toDomain().photoIds)
    }

    @Test
    fun deletingAVisitAlsoDeletesItsPhotos() = runTest {
        val localId = db.visits().insert(visit().toEntity())
        db.visits().insertPhoto(VisitPhotoEntity(visitLocalId = localId, filePath = "fotos/a.jpg"))
        db.visits().insertPhoto(VisitPhotoEntity(visitLocalId = localId, filePath = "fotos/b.jpg"))

        db.visits().delete(visit().copy(localId = localId).toEntity())

        assertTrue(db.visits().photosOfVisit(localId).isEmpty())
    }

    @Test
    fun savingAVisitKeepsAddsAndRemovesPhotos() = runTest {
        val localId = db.visits().saveWithPhotos(visit().toEntity(), emptySet(), listOf("a.jpg", "b.jpg", "c.jpg"))
        val (a, b, c) = db.visits().photosOfVisit(localId).sortedBy { it.id }
        db.visits().updatePhoto(b.copy(serverId = 10))

        // Fica a "a", saem a "b" (já está na API) e a "c" (nunca lá chegou), e entra a "d".
        db.visits().saveWithPhotos(visit().toEntity().copy(localId = localId), setOf(a.id), listOf("d.jpg"))

        assertEquals(listOf("a.jpg", "d.jpg"), db.visits().observe(localId).first()!!.toDomain().photos.map { it.filePath })
        assertEquals(listOf("a.jpg", "d.jpg"), db.visits().photoPaths().sorted())
        val rows = db.visits().photosOfVisit(localId)
        assertEquals(listOf(10), rows.filter { it.isRemoved }.map { it.serverId })
        assertTrue(rows.none { it.id == c.id })
    }

    private fun fromApi(id: Int, notes: String? = null, photoIds: List<Int> = emptyList()) =
        visit(syncState = SyncState.SINCRONIZADO).copy(id = id, notes = notes, photoIds = photoIds, photoCount = photoIds.size)

    @Test
    fun replacingSyncedVisitsKeepsKnownLocalIdsAndUnsentVisits() = runTest {
        db.visits().replaceSynced(listOf(fromApi(1, "antiga", listOf(10, 11)), fromApi(2)).map { it.toEntityWithPhotos() })
        val localId = db.visits().withServerId().first { it.visit.serverId == 1 }.visit.localId
        db.visits().insert(visit(syncState = SyncState.PENDENTE).toEntity())

        db.visits().replaceSynced(listOf(fromApi(1, "nova", listOf(11, 12)), fromApi(3)).map { it.toEntityWithPhotos() })

        val saved = db.visits().observeAll().first().map { it.toDomain() }
        assertEquals(setOf(1, 3, null), saved.map { it.id }.toSet())
        val updated = saved.first { it.id == 1 }
        assertEquals(localId, updated.localId)
        assertEquals("nova", updated.notes)
        assertEquals(setOf(11, 12), updated.photoIds.toSet())
    }

    @Test
    fun markingAVisitAsSentRemovesTheCopyThatCameFromTheApi() = runTest {
        val localId = db.visits().insert(visit().toEntity())
        // A lista da API chegou enquanto a visita era enviada e já a trazia, com o id 5.
        db.visits().replaceSynced(listOf(fromApi(5)).map { it.toEntityWithPhotos() })

        db.visits().markSent(localId, fromApi(5).toEntity())

        val saved = db.visits().observeAll().first().map { it.toDomain() }
        assertEquals(listOf(localId), saved.map { it.localId })
        assertEquals(5, saved.single().id)
        assertEquals(SyncState.SINCRONIZADO, saved.single().syncState)
    }

    @Test
    fun observingAVisitEmitsNullAfterItIsDeleted() = runTest {
        val localId = db.visits().insert(visit().toEntity())
        assertEquals(localId, db.visits().observe(localId).first()?.visit?.localId)

        db.visits().delete(visit().copy(localId = localId).toEntity())

        assertNull(db.visits().observe(localId).first())
    }

    @Test
    fun replacingHivesSwapsTheWholeCache() = runTest {
        db.hives().replaceAll(listOf(hive(1, "Antiga A").toEntity(), hive(2, "Antiga B").toEntity()))

        db.hives().replaceAll(listOf(hive(3, "Nova").toEntity()))

        // Também confirma que enums, datas e campos embutidos (com o co2 nulo) voltam iguais.
        assertEquals(listOf(hive(3, "Nova")), db.hives().observeAll().first().map { it.toDomain() })
    }

    @Test
    fun upsertAddsOrReplacesOneHiveAndDeleteByIdRemovesIt() = runTest {
        db.hives().replaceAll(listOf(hive(1, "Alecrim").toEntity(), hive(2, "Tomilho").toEntity()))

        db.hives().upsert(hive(3, "Rosmaninho").toEntity())
        db.hives().upsert(hive(1, "Alecrim Novo").toEntity())
        db.hives().deleteById(2)

        assertEquals(2, db.hives().count())
        assertEquals(
            listOf(hive(1, "Alecrim Novo"), hive(3, "Rosmaninho")),
            db.hives().observeAll().first().map { it.toDomain() },
        )
    }

    private fun apiary(id: Int, name: String, status: HiveStatus?) =
        Apiary(id, name, "Tomar", 39.6, -8.4, ownerId = 7, hiveCount = if (status == null) 0 else 2, status = status)

    @Test
    fun replacingApiariesSwapsTheWholeCache() = runTest {
        db.apiaries().replaceAll(listOf(apiary(1, "Antigo", HiveStatus.HEALTHY).toEntity()))

        val newApiaries = listOf(apiary(2, "Nabão", HiveStatus.DANGER), apiary(3, "Sem colmeias", null))
        db.apiaries().replaceAll(newApiaries.map { it.toEntity() })

        // Também confirma que um apiário sem colmeias (estado null) volta igual.
        assertEquals(newApiaries, db.apiaries().observeAll().first().map { it.toDomain() })
    }
}
