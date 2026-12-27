package pt.uptomar.dam2026.apisfield.data.photos

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import pt.uptomar.dam2026.apisfield.domain.PhotoLimits
import pt.uptomar.dam2026.apisfield.domain.fitWithin
import java.io.File
import java.io.IOException

/** Reduz uma fotografia. É uma interface para os testes na JVM, onde não há [ImageDecoder]. */
fun interface PhotoReducer {
    /** Grava em [target] a imagem [source] reduzida. Devolve false se ela não se conseguir ler. */
    fun reduce(source: File, target: File): Boolean
}

/**
 * Reduz a fotografia da câmara para um JPEG que a API aceite ([PhotoLimits]).
 *
 * O [ImageDecoder] lê a imagem já reduzida, sem pôr em memória os 12 ou mais megapíxeis da câmara,
 * e roda-a conforme a orientação escrita no ficheiro (EXIF). O JPEG novo não leva o EXIF da câmara,
 * que pode ter a localização.
 *
 * Demora, por isso não se chama na thread principal.
 *
 * Referência: https://developer.android.com/reference/android/graphics/ImageDecoder
 */
object JpegReducer : PhotoReducer {

    private const val FIRST_QUALITY = 85
    private const val LOWEST_QUALITY = 25
    private const val QUALITY_STEP = 15

    override fun reduce(source: File, target: File): Boolean = try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
            // Em memória normal, e não na da placa gráfica, para se poder comprimir a seguir.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (width, height) = fitWithin(info.size.width, info.size.height, PhotoLimits.MAX_SIDE)
            decoder.setTargetSize(width, height)
        }
        compress(bitmap, target).also { bitmap.recycle() }
    } catch (e: IOException) {
        // Ficheiro vazio ou estragado, ou telemóvel sem espaço.
        false
    }

    /** Quase sempre chega a primeira qualidade; só uma imagem com muito detalhe obriga a baixá-la. */
    private fun compress(bitmap: Bitmap, target: File): Boolean {
        for (quality in FIRST_QUALITY downTo LOWEST_QUALITY step QUALITY_STEP) {
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
            if (target.length() <= PhotoLimits.MAX_BYTES) return true
        }
        return false
    }
}
