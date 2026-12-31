package pt.uptomar.dam2026.apisfield

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.repository.SaveResult
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.domain.model.BroodLevel
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Temperament
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.domain.model.VisitInput
import pt.uptomar.dam2026.apisfield.domain.model.VisitPhoto
import java.time.Instant

/**
 * Repositório de visitas falso, com as do telemóvel em memória ([saved]).
 *
 * @param fromApi o que a API devolve: num [refresh] que corre bem, passa a ser o que está guardado.
 * @param saveResult resposta a [save]; sem ela, a visita foi enviada (com o `localId` dado, ou
 * [NEW_LOCAL_ID] se for nova).
 */
class FakeVisits(
    saved: List<Visit> = emptyList(),
    var fromApi: ApiResult<List<Visit>> = ApiResult.Success(saved),
    var deleteResult: ApiResult<Unit> = ApiResult.Success(Unit),
    var saveResult: SaveResult? = null,
    var syncResult: ApiResult<Unit> = ApiResult.Success(Unit),
) : VisitRepository {
    /** Quantas vezes se pediu a lista à API. */
    var calls = 0

    /** Quantas vezes se mandou enviar as pendentes. */
    var syncs = 0

    /** Visitas que se mandou apagar, por ordem. */
    val deleted = mutableListOf<Visit>()

    /** Pedidos a [save], por ordem: o `localId` (null numa visita nova) e o que se gravou. */
    val saves = mutableListOf<Pair<Long?, VisitInput>>()

    override val visits = MutableStateFlow(saved)

    override fun visit(localId: Long): Flow<Visit?> = visits.map { list -> list.find { it.localId == localId } }

    override suspend fun refresh(): ApiResult<Unit> {
        calls++
        return when (val result = fromApi) {
            is ApiResult.Success -> {
                visits.value = result.data
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> result
        }
    }

    override suspend fun delete(visit: Visit): ApiResult<Unit> {
        deleted += visit
        if (deleteResult is ApiResult.Success) visits.update { list -> list - visit }
        return deleteResult
    }

    override suspend fun save(localId: Long?, input: VisitInput): SaveResult {
        saves += localId to input
        return saveResult ?: SaveResult.Sent(localId ?: NEW_LOCAL_ID)
    }

    override suspend fun sendPending(): ApiResult<Unit> {
        syncs++
        if (syncResult is ApiResult.Success) {
            visits.update { list -> list.filter { it.syncState != SyncState.PENDENTE } }
        }
        return syncResult
    }

    companion object {
        /** `localId` que uma visita nova recebe quando o teste não escolhe outro resultado. */
        const val NEW_LOCAL_ID = 100L
    }
}

/** Visita já enviada, para os testes só indicarem o que lhes interessa. Com [id] null, está por enviar. */
fun visit(
    id: Int? = 1,
    localId: Long? = id?.toLong(),
    hive: Int = 1,
    date: Instant = Instant.parse("2026-12-14T10:00:00Z"),
    notes: String? = null,
    photoIds: List<Int> = emptyList(),
    photos: List<VisitPhoto> = emptyList(),
) = Visit(
    id = id,
    hiveId = hive,
    hiveName = "Colmeia $hive",
    date = date,
    queenSeen = true,
    broodLevel = BroodLevel.FORTE,
    temperament = Temperament.CALMA,
    treatment = null,
    notes = notes,
    latitude = null,
    longitude = null,
    photoIds = photoIds,
    photos = photos,
    authorId = 2,
    localId = localId,
    syncState = if (id == null) SyncState.PENDENTE else SyncState.SINCRONIZADO,
)
