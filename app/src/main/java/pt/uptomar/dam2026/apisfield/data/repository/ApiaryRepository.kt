package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pt.uptomar.dam2026.apisfield.data.local.ApiaryDao
import pt.uptomar.dam2026.apisfield.data.local.toDomain
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.data.remote.toRequest
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.ApiaryInput

/** Apiários do utilizador. É uma interface para os ViewModels serem testados com uma versão falsa, sem rede. */
interface ApiaryRepository {
    /**
     * A última lista guardada no telemóvel, por nome. Vazia se ainda não se pediu nenhuma
     * ([apiaries]). O painel mostra-a quando não há rede.
     */
    val cachedApiaries: Flow<List<Apiary>>

    /**
     * Pede a lista de apiários à API, cada um com o número de colmeias e o pior estado entre elas.
     * O administrador recebe os de todos os utilizadores. Quando o pedido corre bem, a lista fica
     * também guardada no telemóvel.
     */
    suspend fun apiaries(): ApiResult<List<Apiary>>

    /** Pede um apiário, para o formulário o editar com os dados mais recentes. */
    suspend fun apiary(id: Int): ApiResult<Apiary>

    /** Cria um apiário, que fica do utilizador. */
    suspend fun create(input: ApiaryInput): ApiResult<Apiary>

    /** Altera o apiário [id]. As colmeias dele passam a mostrar a localização nova. */
    suspend fun update(id: Int, input: ApiaryInput): ApiResult<Apiary>

    /** Apaga o apiário [id]. Falha com [ApiError.Conflict] se ele ainda tiver colmeias. */
    suspend fun delete(id: Int): ApiResult<Unit>
}

/** Implementação real, sobre a API, com uma cópia da última lista no Room ([cache]). */
class ApiaryRepositoryImpl(
    private val api: ApiService,
    private val cache: ApiaryDao,
) : ApiaryRepository {

    override val cachedApiaries: Flow<List<Apiary>> = cache.observeAll().map { list -> list.map { it.toDomain() } }

    /**
     * Se o pedido falhar, a cache fica como estava: mais vale a lista antiga do que nenhuma.
     * Se só a gravação na cache falhar, a lista chega na mesma ([writeToCache]).
     */
    override suspend fun apiaries(): ApiResult<List<Apiary>> {
        val result = safeApiCall { api.getApiaries().map { it.toDomain() } }
        if (result is ApiResult.Success) {
            writeToCache { cache.replaceAll(result.data.map { it.toEntity() }) }
        }
        return result
    }

    override suspend fun apiary(id: Int): ApiResult<Apiary> =
        safeApiCall { api.getApiary(id).toDomain() }

    // A cache não é atualizada aqui: o painel volta a pedir a lista quando o formulário fecha.
    override suspend fun create(input: ApiaryInput): ApiResult<Apiary> =
        safeApiCall { api.createApiary(input.toRequest()).toDomain() }

    override suspend fun update(id: Int, input: ApiaryInput): ApiResult<Apiary> =
        safeApiCall { api.updateApiary(id, input.toRequest()).toDomain() }

    override suspend fun delete(id: Int): ApiResult<Unit> =
        safeApiCall { api.deleteApiary(id) }
}
