package pt.uptomar.dam2026.apisfield.data.photos

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Ficheiros das fotografias das visitas.
 *
 * Há duas pastas, ambas privadas da app:
 *  - [draftDir], as que se tiram no formulário e ainda não foram gravadas. São apagadas ao abrir
 *    um formulário novo ([deleteDrafts]). Não fica na cache: o ficheiro levava de lá o grupo ao ser
 *    movido, e o Android contava as fotografias gravadas como cache;
 *  - [savedDir], as das visitas gravadas. O caminho de cada uma está no Room (`fotos_visita`).
 *
 * @param io onde correm as leituras e as escritas; nos testes, o dispatcher do teste.
 * @param clearImageCache esvazia a cache das imagens já descarregadas da API (ver [deleteAll]).
 */
class PhotoStore(
    private val savedDir: File,
    private val draftDir: File,
    private val reducer: PhotoReducer,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clearImageCache: () -> Unit = {},
) {

    /** Ficheiro novo, ainda vazio, para a app da câmara escrever a fotografia. */
    fun newDraft(): File {
        draftDir.mkdirs()
        return File(draftDir, "${UUID.randomUUID()}.jpg")
    }

    /** Troca a fotografia da câmara por uma reduzida, e devolve essa. Null se não se conseguir ler. */
    suspend fun reduceDraft(original: File): File? = withContext(io) {
        val reduced = newDraft()
        val isReduced = reducer.reduce(original, reduced)
        original.delete()
        if (isReduced) reduced else null.also { reduced.delete() }
    }

    /** Apaga as fotografias por gravar que tenham ficado de um formulário abandonado. */
    suspend fun deleteDrafts() = withContext(io) { deleteFilesIn(draftDir) }

    /** Caminho que a fotografia [draftPath] terá depois de [keep]. */
    fun savedPath(draftPath: String): String = File(savedDir, File(draftPath).name).path

    /** Passa a fotografia [draftPath] para a pasta das gravadas. */
    suspend fun keep(draftPath: String) = withContext(io) {
        savedDir.mkdirs()
        try {
            Files.move(File(draftPath).toPath(), File(savedPath(draftPath)).toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: IOException) {
            // O ficheiro perdeu-se. Sem ele, o envio tira a fotografia da visita.
        }
        Unit
    }

    /** Conteúdo da fotografia [path], ou null se o ficheiro já não existir. */
    suspend fun read(path: String): ByteArray? = withContext(io) {
        try {
            File(path).readBytes()
        } catch (e: IOException) {
            null
        }
    }

    /**
     * Apaga as fotografias gravadas que já não são de nenhuma visita. Assim não é preciso apagar
     * ficheiros em cada sítio onde uma visita ou uma fotografia pode desaparecer.
     *
     * Os ficheiros listam-se antes de se pedirem os caminhos em uso ([usedPaths]): uma fotografia
     * que se grave entretanto não está na lista, por isso não corre o risco de ser apagada.
     */
    suspend fun deleteUnused(usedPaths: suspend () -> List<String>) = withContext(io) {
        val files = savedDir.listFiles().orEmpty()
        if (files.isEmpty()) return@withContext
        val used = usedPaths().toSet()
        files.filter { it.path !in used }.forEach { it.delete() }
    }

    /** Apaga todas as fotografias do telemóvel, também as que só lá estavam para se verem mais depressa. */
    fun deleteAll() {
        deleteFilesIn(savedDir)
        deleteFilesIn(draftDir)
        clearImageCache()
    }

    private fun deleteFilesIn(dir: File) = dir.listFiles().orEmpty().forEach { it.delete() }
}
