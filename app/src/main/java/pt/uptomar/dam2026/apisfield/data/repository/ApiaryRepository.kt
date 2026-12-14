package pt.uptomar.dam2026.apisfield.data.repository

import pt.uptomar.dam2026.apisfield.data.local.ApiaryDao
import pt.uptomar.dam2026.apisfield.data.local.toEntity
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.model.Apiary

/** Apiários do utilizador. É uma interface para os ViewModels serem testados com uma versão falsa, sem rede. */
interface ApiaryRepository {
    /**
     * Pede a lista de apiários à API, cada um com o número de colmeias e o pior estado entre elas.
     * O administrador recebe os de todos os utilizadores. Quando o pedido corre bem, a lista fica
     * também guardada no telemóvel.
     */
    suspend fun apiarios(): ApiResult<List<Apiary>>
}

/** Implementação real, sobre a API, com uma cópia da última lista no Room ([cache]). */
class ApiaryRepositoryImpl(
    private val api: ApiService,
    private val cache: ApiaryDao,
) : ApiaryRepository {

    /**
     * Se o pedido falhar, a cache fica como estava: mais vale a lista antiga do que nenhuma.
     * Se só a gravação na cache falhar, a lista chega na mesma ([gravarNaCache]).
     */
    override suspend fun apiarios(): ApiResult<List<Apiary>> {
        val resultado = safeApiCall { api.getApiaries().map { it.toDomain() } }
        if (resultado is ApiResult.Sucesso) {
            gravarNaCache { cache.substituirTodos(resultado.dados.map { it.toEntity() }) }
        }
        return resultado
    }
}
