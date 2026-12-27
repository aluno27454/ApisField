package pt.uptomar.dam2026.apisfield.ui.visits

import android.widget.ImageView
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import pt.uptomar.dam2026.apisfield.BuildConfig
import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import java.io.File

/**
 * Mostra a fotografia: a do telemóvel, se lá estiver, senão a da API. Se não se conseguir carregar
 * (sem rede, por exemplo), fica o ícone de imagem em falta.
 *
 * O Coil reduz a imagem ao tamanho da view e cancela o pedido se a view desaparecer.
 */
fun ImageView.showPhoto(photo: VisitPhoto) {
    val source: Any? = photo.filePath?.let(::File)?.takeIf { it.exists() }
        ?: photo.serverId?.let { "${BuildConfig.API_BASE_URL}api/photos/$it" }
    load(source) {
        crossfade(true)
        error(R.drawable.ic_broken_image)
    }
}
