package pt.uptomar.dam2026.apisfield.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.data.local.AppDatabase
import pt.uptomar.dam2026.apisfield.data.local.SessionStore
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.photos.JpegReducer
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import pt.uptomar.dam2026.apisfield.data.remote.createApiService
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.Role
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.User
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import java.io.File
import java.time.Instant

/**
 * Testes do fim de sessão no [AuthRepositoryImpl]: contar os registos por enviar e apagar os
 * dados locais.
 *
 * Usa uma base de dados em memória e a sessão real (SharedPreferences da app de teste). A API não
 * é chamada nestes testes, por isso o endereço do cliente não interessa.
 */
@RunWith(AndroidJUnit4::class)
class AuthRepositoryImplTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var session: SessionStore
    private lateinit var photosDir: File
    private lateinit var repository: AuthRepositoryImpl

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        session = SessionStore(context)
        val api = createApiService("http://localhost/", { null }, logRequests = false)
        photosDir = File(context.cacheDir, "teste-fotos").apply { mkdirs() }
        repository = AuthRepositoryImpl(api, session, db, PhotoStore(photosDir, File(photosDir, "rascunhos"), JpegReducer))
        session.save("token-de-teste", User(7, "Samuel Ponte", "samuel@apisfield.pt", Role.USER))
    }

    @After
    fun tearDown() {
        session.clear()
        db.close()
        photosDir.deleteRecursively()
    }

    private fun visit(state: SyncState) = Visit(
        id = null, hiveId = 3, hiveName = "Colmeia do Olival", date = Instant.parse("2026-11-20T10:00:00Z"),
        queenSeen = true, broodLevel = BroodLevel.MEDIA, temperament = Temperament.CALMA, treatment = null,
        notes = null, latitude = null, longitude = null, photoIds = emptyList(), authorId = 7, syncState = state,
    )

    @Test
    fun pendingAndRejectedVisitsCountAsUnsentButSyncedDoNot() = runTest {
        db.visits().insert(visit(SyncState.PENDENTE).toEntity())
        db.visits().insert(visit(SyncState.ERRO).toEntity())
        db.visits().insert(visit(SyncState.SINCRONIZADO).toEntity())

        assertEquals(2, repository.unsentVisitCount())
    }

    @Test
    fun logoutDeletesLocalDataAndTheSession() = runTest {
        db.visits().insert(visit(SyncState.PENDENTE).toEntity())
        db.visits().insert(visit(SyncState.SINCRONIZADO).toEntity())
        val photo = File(photosDir, "foto.jpg").apply { writeText("foto") }

        repository.logout()

        assertFalse(photo.exists())
        assertTrue(db.visits().observeAll().first().isEmpty())
        assertEquals(0, repository.unsentVisitCount())
        assertNull(session.token)
        assertNull(session.user.value)
    }

    @Test
    fun theSameUserKeepsUnsentVisitsAfterTheSessionExpires() = runTest {
        db.visits().insert(visit(SyncState.PENDENTE).toEntity())
        session.clear() // o que o AppContainer faz quando a API responde 401

        repository.startSession("outro-token", User(7, "Samuel Ponte", "samuel@apisfield.pt", Role.USER))

        assertEquals(1, repository.unsentVisitCount())
    }

    @Test
    fun anotherUserDoesNotSeeTheVisitsOfThePreviousOne() = runTest {
        db.visits().insert(visit(SyncState.PENDENTE).toEntity())
        session.clear()

        repository.startSession("outro-token", User(8, "André Vassalo", "andre@apisfield.pt", Role.USER))

        assertTrue(db.visits().observeAll().first().isEmpty())
        assertEquals(8, session.user.value?.id)
    }
}
