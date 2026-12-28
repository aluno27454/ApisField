package pt.uptomar.dam2026.apisfield.data.photos

import android.os.Process
import android.system.Os
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.ApisFieldApp
import java.io.File

/** Testes das pastas que a app usa mesmo para as fotografias (ver o `AppContainer`). */
@RunWith(AndroidJUnit4::class)
class PhotoFoldersTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as ApisFieldApp
    private val store = app.container.photoStore

    /**
     * O Android soma o espaço de cada app pelo grupo dos ficheiros, e os que nascem na cache têm um
     * grupo próprio, que levam consigo quando são movidos.
     */
    @Test
    fun savedPhotoDoesNotCountAsCache() = runTest {
        val draft = store.newDraft().apply { writeText("foto") }
        store.keep(draft.path)
        val saved = File(store.savedPath(draft.path))

        try {
            assertEquals(Process.myUid(), Os.stat(saved.path).st_gid)
        } finally {
            saved.delete()
        }
    }

    /** Se a pasta não estiver no `photo_paths.xml`, o botão de tirar foto rebenta. */
    @Test
    fun cameraCanWriteToADraft() {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fotos", store.newDraft())

        assertEquals("${app.packageName}.fotos", uri.authority)
    }
}
