package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pt.uptomar.dam2026.apisfield.data.local.HiveDao
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.data.remote.toRequest
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory
import pt.uptomar.dam2026.apisfield.domain.model.HiveInput

/** Colmeias do utilizador. É uma interface para os ViewModels serem testados com uma versão falsa, sem rede. */
interface HiveRepository {
    /** A última lista completa guardada no telemóvel, por nome. Vazia se ainda não se pediu nenhuma ([hives]). */
    val cachedHives: Flow<List<Hive>>

    /**
     * Pede a lista de colmeias à API. O administrador recebe as de todos os utilizadores.
     * Quando o pedido corre bem, a lista fica também guardada no telemóvel.
     */
    suspend fun hives(): ApiResult<List<Hive>>

    /**
     * Pede à API só as colmeias de um apiário. Não mexe na cache, que guarda a lista completa
     * (ver [hives]).
     */
    suspend fun hivesOfApiary(apiaryId: Int): ApiResult<List<Hive>>

    /** Pede uma colmeia à API. Se não existir ou for de outro utilizador, o erro é NotFound. */
    suspend fun hive(id: Int): ApiResult<Hive>

    /** Pede as leituras dos últimos 7 dias de uma colmeia. */
    suspend fun history(id: Int): ApiResult<HiveHistory>

    /**
     * Cria uma colmeia no apiário escolhido. Fica do dono do apiário.
     *
     * Em [create], [update] e [delete], quando a API aceita a mudança, a cache ([cachedHives]) muda
     * também, para o formulário das visitas a ver logo. Se a cache estiver vazia, fica vazia: a
     * lista ainda não foi pedida, e uma colmeia sozinha ia parecer a lista toda.
     */
    suspend fun create(input: HiveInput): ApiResult<Hive>

    /** Altera a colmeia [id]. Com outro apiário, muda-a de sítio; só pode ir para um do mesmo dono. */
    suspend fun update(id: Int, input: HiveInput): ApiResult<Hive>

    /**
     * Apaga a colmeia [id]. Na API, as visitas, as fotografias e os alertas dela vão também.
     * Se a API responder que já não existe (NotFound), sai na mesma da cache.
     */
    suspend fun delete(id: Int): ApiResult<Unit>
}

/**
 * Implementação real, sobre a API, com uma cópia da última lista no Room ([cache]).
 *
 * A cache serve os filtros das visitas. Mostrá-la no painel quando não há rede é a issue #25, e a
 * escolha do apiário mais próximo nas visitas (#16) também a vai ler.
 */
class HiveRepositoryImpl(
    private val api: ApiService,
    private val cache: HiveDao,
) : HiveRepository {

    override val cachedHives: Flow<List<Hive>> = cache.observeAll().map { list -> list.map { it.toDomain() } }

    /**
     * Se o pedido falhar, a cache fica como estava: mais vale a lista antiga do que nenhuma.
     * Se só a gravação na cache falhar, a lista chega na mesma ([writeToCache]).
     */
    override suspend fun hives(): ApiResult<List<Hive>> {
        val result = safeApiCall { api.getHives().map { it.toDomain() } }
        if (result is ApiResult.Success) {
            writeToCache { cache.replaceAll(result.data.map { it.toEntity() }) }
        }
        return result
    }

    override suspend fun hivesOfApiary(apiaryId: Int): ApiResult<List<Hive>> =
        safeApiCall { api.getHives(apiaryId).map { it.toDomain() } }

    override suspend fun hive(id: Int): ApiResult<Hive> =
        safeApiCall { api.getHive(id).toDomain() }

    override suspend fun history(id: Int): ApiResult<HiveHistory> =
        safeApiCall { api.getHiveHistory(id).toDomain() }

    override suspend fun create(input: HiveInput): ApiResult<Hive> =
        saveInCache(safeApiCall { api.createHive(input.toRequest()).toDomain() })

    override suspend fun update(id: Int, input: HiveInput): ApiResult<Hive> =
        saveInCache(safeApiCall { api.updateHive(id, input.toRequest()).toDomain() })

    override suspend fun delete(id: Int): ApiResult<Unit> {
        val result = safeApiCall { api.deleteHive(id) }
        val gone = result is ApiResult.Success ||
            (result is ApiResult.Failure && result.error == ApiError.NotFound)
        if (gone) writeToCache { cache.deleteById(id) }
        return result
    }

    /**
     * Guarda na cache a colmeia que a API devolveu, se a cache já tiver a lista. Se só a gravação
     * falhar, a mudança chega na mesma ao ecrã ([writeToCache]). Devolve o [result] tal como veio.
     */
    private suspend fun saveInCache(result: ApiResult<Hive>): ApiResult<Hive> {
        if (result is ApiResult.Success) {
            writeToCache { if (cache.count() > 0) cache.upsert(result.data.toEntity()) }
        }
        return result
    }
}
