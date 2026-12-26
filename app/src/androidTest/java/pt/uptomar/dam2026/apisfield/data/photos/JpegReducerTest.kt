package pt.uptomar.dam2026.apisfield.data.photos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pt.uptomar.dam2026.apisfield.domain.PhotoLimits
import java.io.File
import kotlin.random.Random

/** Testes do [JpegReducer]. São instrumentados porque ler e gravar imagens é do Android. */
@RunWith(AndroidJUnit4::class)
class JpegReducerTest {

    private lateinit var source: File
    private lateinit var target: File

    @Before
    fun setUp() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        source = File(cache, "teste-original.jpg")
        target = File(cache, "teste-reduzida.jpg")
    }

    @After
    fun tearDown() {
        source.delete()
        target.delete()
    }

    /** Grava em [source] uma fotografia só com ruído, que é o que menos se consegue comprimir. */
    private fun writeNoise(width: Int, height: Int) {
        val random = Random(1)
        val pixels = IntArray(width * height) { random.nextInt() or (0xFF shl 24) }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
    }

    private fun sizeOfTarget(): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(target.path, options)
        assertEquals("image/jpeg", options.outMimeType)
        return options.outWidth to options.outHeight
    }

    @Test
    fun largePhotoFitsTheLimitsOfTheApi() {
        writeNoise(4000, 3000)
        assertTrue(source.length() > PhotoLimits.MAX_BYTES)

        assertTrue(JpegReducer.reduce(source, target))

        assertEquals(1920 to 1440, sizeOfTarget())
        assertTrue("${target.length()} bytes", target.length() <= PhotoLimits.MAX_BYTES)
    }

    @Test
    fun rotatedPhotoComesOutUprightAndWithoutTheCameraData() {
        writeNoise(400, 300)
        ExifInterface(source.path).run {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_MODEL, "Telemóvel")
            saveAttributes()
        }

        assertTrue(JpegReducer.reduce(source, target))

        assertEquals(300 to 400, sizeOfTarget())
        assertNull(ExifInterface(target.path).getAttribute(ExifInterface.TAG_MODEL))
    }

    @Test
    fun emptyOrBrokenFileIsRefused() {
        source.writeBytes(ByteArray(0))
        assertFalse(JpegReducer.reduce(source, target))

        source.writeText("isto não é uma imagem")
        assertFalse(JpegReducer.reduce(source, target))
    }
}
