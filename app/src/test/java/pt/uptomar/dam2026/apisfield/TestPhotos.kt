package pt.uptomar.dam2026.apisfield

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import pt.uptomar.dam2026.apisfield.data.photos.PhotoReducer
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import java.io.File

/** "Reduz" uma fotografia copiando-a. Um ficheiro vazio ou em falta conta como ilegível. */
val copyReducer = PhotoReducer { source, target ->
    (source.length() > 0).also { if (it) source.copyTo(target, overwrite = true) }
}

/** Fotografias numa pasta temporária [root], sem o Android. */
fun photoStore(root: File, io: CoroutineDispatcher = Dispatchers.Unconfined) =
    PhotoStore(File(root, "gravadas"), File(root, "rascunhos"), copyReducer, io)
