package pt.uptomar.dam2026.apisfield.data.repository

import pt.uptomar.dam2026.apisfield.data.local.HiveDao
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.domain.model.HiveHistory

/** Colmeias do utilizador. É uma interface para os ViewModels serem testados com uma versão falsa, sem rede. */
interface HiveRepository {
    /**
     * Pede a lista de colmeias à API. O administrador recebe as de todos os utilizadores.
     * Quando o pedido corre bem, a lista fica também guardada no telemóvel.
     */
    suspend fun colmeias(): ApiResult<List<Hive>>

    /**
     * Pede à API só as colmeias de um apiário. Não mexe na cache, que guarda a lista completa
     * (ver [colmeias]).
     */
    suspend fun colmeiasDoApiario(apiaryId: Int): ApiResult<List<Hive>>

    /** Pede uma colmeia à API. Se não existir ou for de outro utilizador, o erro é NaoEncontrado. */
    suspend fun colmeia(id: Int): ApiResult<Hive>

    /** Pede as leituras dos últimos 7 dias de uma colmeia. */
    suspend fun historico(id: Int): ApiResult<HiveHistory>
}

/**
 * Implementação real, sobre a API, com uma cópia da última lista no Room ([cache]).
 *
 * Por agora a cache só é escrita. Mostrá-la quando não há rede é a issue #25, e a escolha do
 * apiário mais próximo nas visitas (#16) também a vai ler.
 */
class HiveRepositoryImpl(
    private val api: ApiService,
    private val cache: HiveDao,
) : HiveRepository {

    /**
     * Se o pedido falhar, a cache fica como estava: mais vale a lista antiga do que nenhuma.
     * Se só a gravação na cache falhar, a lista chega na mesma ([gravarNaCache]).
     */
    override suspend fun colmeias(): ApiResult<List<Hive>> {
        val resultado = safeApiCall { api.getHives().map { it.toDomain() } }
        if (resultado is ApiResult.Sucesso) {
            gravarNaCache { cache.substituirTodas(resultado.dados.map { it.toEntity() }) }
        }
        return resultado
    }

    override suspend fun colmeiasDoApiario(apiaryId: Int): ApiResult<List<Hive>> =
        safeApiCall { api.getHives(apiaryId).map { it.toDomain() } }

    override suspend fun colmeia(id: Int): ApiResult<Hive> =
        safeApiCall { api.getHive(id).toDomain() }

    override suspend fun historico(id: Int): ApiResult<HiveHistory> =
        safeApiCall { api.getHiveHistory(id).toDomain() }
}
