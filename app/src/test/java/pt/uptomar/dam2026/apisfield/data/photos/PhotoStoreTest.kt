package pt.uptomar.dam2026.apisfield.data.photos

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import pt.uptomar.dam2026.apisfield.photoStore
import java.io.File

/** Testes do [PhotoStore], com ficheiros a sério numa pasta temporária. */
class PhotoStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var store: PhotoStore

    @Before
    fun setUp() {
        store = photoStore(folder.root)
    }

    /** Tira e grava uma fotografia com [content] e devolve o caminho dela. */
    private suspend fun savedPhoto(content: String): String {
        val draft = store.newDraft().apply { writeText(content) }
        store.keep(draft.path)
        return store.savedPath(draft.path)
    }

    @Test
    fun reducingReplacesTheCameraFile() = runTest {
        val camera = store.newDraft().apply { writeText("foto") }

        val reduced = store.reduceDraft(camera)!!

        assertEquals("foto", reduced.readText())
        assertFalse(camera.exists())
    }

    @Test
    fun unreadablePhotoLeavesNothingBehind() = runTest {
        val camera = store.newDraft().apply { createNewFile() }

        assertNull(store.reduceDraft(camera))

        assertEquals(0, camera.parentFile!!.listFiles()!!.size)
    }

    @Test
    fun keptPhotoLeavesTheDraftsAndCanBeRead() = runTest {
        val draft = store.newDraft().apply { writeText("foto") }

        store.keep(draft.path)

        assertFalse(draft.exists())
        assertArrayEquals("foto".toByteArray(), store.read(store.savedPath(draft.path)))
    }

    @Test
    fun missingFilesDoNotCrash() = runTest {
        store.keep(File(folder.root, "nao-existe.jpg").path)

        assertNull(store.read(File(folder.root, "nao-existe.jpg").path))
    }

    @Test
    fun onlyPhotosWithoutAVisitAreDeleted() = runTest {
        val used = savedPhoto("a")
        val unused = savedPhoto("b")

        store.deleteUnused { listOf(used) }

        assertTrue(File(used).exists())
        assertFalse(File(unused).exists())
    }

    @Test
    fun photoSavedWhileCleaningIsNotDeleted() = runTest {
        savedPhoto("antiga")
        var new = ""

        // A lista de caminhos em uso já não apanha a nova, gravada mesmo a seguir.
        store.deleteUnused { emptyList<String>().also { new = savedPhoto("nova") } }

        assertTrue(File(new).exists())
    }

    @Test
    fun deletingEverythingRemovesSavedPhotosAndDrafts() = runTest {
        val saved = savedPhoto("a")
        val draft = store.newDraft().apply { writeText("b") }

        store.deleteAll()

        assertFalse(File(saved).exists())
        assertFalse(draft.exists())
    }
}
