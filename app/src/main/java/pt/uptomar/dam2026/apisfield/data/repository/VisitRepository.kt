package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pt.uptomar.dam2026.apisfield.data.local.VisitDao
import pt.uptomar.dam2026.apisfield.data.local.VisitEntity
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.local.toEntityWithPhotos
import pt.uptomar.dam2026.apisfield.data.photos.PhotoStore
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.dto.VisitRequest
import pt.uptomar.dam2026.apisfield.data.remote.jpegBody
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.GeoPoint
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import java.util.concurrent.ConcurrentHashMap

/**
 * Visitas às colmeias. Os ecrãs leem sempre as do telemóvel, que juntam as da API com as que ainda
 * estão por enviar; por isso o histórico também se vê sem rede.
 *
 * É uma interface para os ViewModels serem testados com uma versão falsa, sem rede.
 */
interface VisitRepository {
    /** Todas as visitas, da mais recente para a mais antiga. Emite outra vez sempre que alguma muda. */
    val visits: Flow<List<Visit>>

    /** A visita com o id [localId] no telemóvel, ou null se não existir (por exemplo, depois de apagada). */
    fun visit(localId: Long): Flow<Visit?>

    /** Pede as visitas à API e atualiza as do telemóvel. As que estão por enviar não mudam. */
    suspend fun refresh(): ApiResult<Unit>

    /**
     * Apaga a visita. Uma que já foi enviada apaga-se primeiro na API: sem rede, dá erro e continua
     * cá. Uma que nunca foi enviada só existe no telemóvel e apaga-se logo.
     */
    suspend fun delete(visit: Visit): ApiResult<Unit>

    /**
     * Grava a visita no telemóvel, como `PENDENTE`, e tenta enviá-la logo. Com [localId] null cria
     * uma visita nova; senão altera a que já existe (enviada ou não).
     *
     * As fotografias seguem depois da visita. Se uma falhar, a visita fica por enviar (ou com erro,
     * se a API a recusar), e gravar outra vez envia só o que falta.
     *
     * Mesmo que o envio falhe, a visita fica guardada: o resultado diz em que estado ficou.
     */
    suspend fun save(localId: Long?, input: VisitInput): SaveResult
}

/** Como ficou uma visita gravada com [VisitRepository.save]. Em todos os casos, está no telemóvel. */
sealed interface SaveResult {
    /** Id da visita no telemóvel: gravar outra vez com ele altera a mesma visita. */
    val localId: Long

    /** A API aceitou-a: está `SINCRONIZADO`. */
    data class Sent(override val localId: Long) : SaveResult

    /** Não chegou à API (sem rede, API em baixo): fica `PENDENTE`, para enviar mais tarde. */
    data class Pending(override val localId: Long, val error: ApiError) : SaveResult

    /** A API recusou-a ([error]): fica com `ERRO`, porque enviar outra vez igual não resolve. */
    data class Rejected(override val localId: Long, val error: ApiError) : SaveResult
}

/**
 * Implementação real: as visitas estão no Room ([dao]) e a API só o atualiza.
 *
 * @param photos ficheiros das fotografias.
 * @param currentUserId id de quem tem a sessão iniciada, que fica como autor das visitas novas.
 */
class VisitRepositoryImpl(
    private val api: ApiService,
    private val dao: VisitDao,
    private val photos: PhotoStore,
    private val currentUserId: () -> Int?,
) : VisitRepository {

    /**
     * Ids na API das visitas apagadas nesta execução da app. Uma lista pedida antes de apagar pode
     * chegar depois, ainda com a visita, e não a pode trazer de volta.
     */
    private val deletedIds: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    override val visits: Flow<List<Visit>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun visit(localId: Long): Flow<Visit?> = dao.observe(localId).map { it?.toDomain() }

    override suspend fun refresh(): ApiResult<Unit> =
        when (val result = safeApiCall { api.getVisits().map { it.toDomain() } }) {
            is ApiResult.Success -> {
                val list = result.data.filter { it.id !in deletedIds }
                writeToCache {
                    dao.replaceSynced(list.map { it.toEntityWithPhotos() })
                    photos.deleteUnused(dao::photoPaths)
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> result
        }

    override suspend fun delete(visit: Visit): ApiResult<Unit> {
        if (visit.id != null) {
            val result = safeApiCall { api.deleteVisit(visit.id) }
            // NotFound: já não existe na API (foi apagada noutro telemóvel), falta só tirá-la daqui.
            if (result is ApiResult.Failure && result.error != ApiError.NotFound) return result
            deletedIds += visit.id
        }
        dao.delete(visit.toEntity())
        photos.deleteUnused(dao::photoPaths)
        return ApiResult.Success(Unit)
    }

    override suspend fun save(localId: Long?, input: VisitInput): SaveResult {
        val old = localId?.let { dao.find(it) }
        // Mantém a posição que a visita já tinha, a não ser que tenha mudado de colmeia (a API recusou-a
        // e o formulário ficou aberto): aí a posição podia ser a de outro apiário.
        val location = input.location ?: old?.takeIf { it.hiveId == input.hiveId }?.location()
        val visit = VisitEntity(
            localId = old?.localId ?: 0,
            serverId = old?.serverId,
            hiveId = input.hiveId,
            hiveName = input.hiveName,
            date = input.date,
            queenSeen = input.queenSeen,
            broodLevel = input.broodLevel,
            temperament = input.temperament,
            treatment = input.treatment,
            notes = input.notes,
            latitude = location?.latitude,
            longitude = location?.longitude,
            authorId = old?.authorId ?: currentUserId() ?: 0,
            syncState = SyncState.PENDENTE,
        )
        val savedId = savePhotosAndVisit(visit, input.photos)
        return send(visit.copy(localId = savedId))
    }

    /**
     * Grava no telemóvel a visita e as suas fotografias, e devolve o `localId`.
     *
     * Primeiro o Room e só depois os ficheiros: se a app fechar a meio, fica uma linha sem ficheiro,
     * que o envio ignora, e nunca um ficheiro que mais ninguém encontra.
     */
    private suspend fun savePhotosAndVisit(visit: VisitEntity, list: List<VisitPhoto>): Long {
        val drafts = list.filter { it.id == null }.mapNotNull { it.filePath }
        val savedId = dao.saveWithPhotos(visit, list.mapNotNull { it.id }.toSet(), drafts.map(photos::savedPath))
        drafts.forEach { photos.keep(it) }
        photos.deleteUnused(dao::photoPaths)
        return savedId
    }

    /**
     * Envia a visita e depois as fotografias: cria-a na API se ainda lá não existir, senão envia as
     * alterações. Enquanto houver fotografias por tratar, continua PENDENTE.
     */
    private suspend fun send(visit: VisitEntity): SaveResult {
        val body = visit.toRequest()
        val serverId = visit.serverId
        val result = safeApiCall {
            if (serverId == null) api.createVisit(visit.hiveId, body).toDomain()
            else api.updateVisit(serverId, body).toDomain()
        }
        if (result is ApiResult.Failure) return notSent(visit, result.error)

        val sent = (result as ApiResult.Success).data.toEntity().copy(localId = visit.localId)
        val hasPhotosToSend = dao.photosOfVisit(visit.localId).any { it.isRemoved || it.serverId == null }
        if (hasPhotosToSend) {
            val waiting = sent.copy(syncState = SyncState.PENDENTE)
            dao.markSent(visit.localId, waiting)
            sendPhotos(waiting)?.let { error -> return notSent(waiting, error) }
        }
        dao.markSent(visit.localId, sent)
        return SaveResult.Sent(visit.localId)
    }

    /** O envio da visita (ou de uma das suas fotografias) falhou com [error]. Guarda em que estado fica. */
    private suspend fun notSent(visit: VisitEntity, error: ApiError): SaveResult = when (error) {
        // Pode ser só desta vez: fica PENDENTE e segue mais tarde.
        ApiError.NoConnection, ApiError.Unauthorized, is ApiError.Server, ApiError.InvalidResponse ->
            SaveResult.Pending(visit.localId, error)
        // A API não a aceita assim (dados recusados, colmeia que já não existe...).
        ApiError.Forbidden, ApiError.NotFound, ApiError.Conflict, is ApiError.Validation -> {
            dao.update(visit.copy(syncState = SyncState.ERRO))
            SaveResult.Rejected(visit.localId, error)
        }
    }

    /**
     * Apaga na API as fotografias tiradas da visita e envia as novas. Para no primeiro erro, que
     * devolve; o que já ficou feito está marcado no Room e não se repete.
     */
    private suspend fun sendPhotos(visit: VisitEntity): ApiError? {
        val visitId = requireNotNull(visit.serverId)
        val (removed, current) = dao.photosOfVisit(visit.localId).partition { it.isRemoved }

        // Primeiro as que saem: a visita pode já ter as 5 que a API permite.
        for (photo in removed) {
            val result = safeApiCall { photo.serverId?.let { api.deletePhoto(it) } }
            if (result is ApiResult.Failure && result.error != ApiError.NotFound) return result.error
            dao.deletePhoto(photo)
        }
        for (photo in current.filter { it.serverId == null }.sortedBy { it.id }) {
            val jpeg = photos.read(photo.filePath)
            if (jpeg == null) {
                // O ficheiro perdeu-se: sem ele não há nada para enviar, hoje ou mais tarde.
                dao.deletePhoto(photo)
                continue
            }
            when (val result = safeApiCall { api.uploadVisitPhoto(visitId, jpeg.jpegBody()) }) {
                is ApiResult.Success -> dao.updatePhoto(photo.copy(serverId = result.data.id))
                is ApiResult.Failure -> return result.error
            }
        }
        return null
    }

    private fun VisitEntity.location(): GeoPoint? =
        if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null

    private fun VisitEntity.toRequest() = VisitRequest(
        date = date.toString(),
        queenSeen = queenSeen,
        broodLevel = broodLevel.apiValue,
        temperament = temperament.apiValue,
        treatment = treatment,
        notes = notes,
        latitude = latitude,
        longitude = longitude,
    )
}
