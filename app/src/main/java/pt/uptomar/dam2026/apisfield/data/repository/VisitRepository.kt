package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pt.uptomar.dam2026.apisfield.data.local.VisitDao
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.local.toEntityWithPhotos
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.model.Visit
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
}

/** Implementação real: as visitas estão no Room ([dao]) e a API só o atualiza. */
class VisitRepositoryImpl(
    private val api: ApiService,
    private val dao: VisitDao,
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
                writeToCache { dao.replaceSynced(list.map { it.toEntityWithPhotos() }) }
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
        return ApiResult.Success(Unit)
    }
}
