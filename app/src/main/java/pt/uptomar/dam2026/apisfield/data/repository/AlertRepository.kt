package pt.uptomar.dam2026.apisfield.data.repository

import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.model.Alert

/** Alertas das colmeias do utilizador. É uma interface para os ViewModels serem testados com uma versão falsa, sem rede. */
interface AlertRepository {
    /**
     * Pede os alertas à API, do mais recente para o mais antigo. É este pedido que faz a API
     * verificar as leituras e gerar os alertas novos.
     */
    suspend fun alertas(): ApiResult<List<Alert>>

    /** Marca o alerta [id] como lido e devolve-o atualizado. */
    suspend fun marcarComoLido(id: Int): ApiResult<Alert>
}

/** Implementação real, sobre a API. Os alertas não ficam no Room: sem rede, não há leituras novas. */
class AlertRepositoryImpl(private val api: ApiService) : AlertRepository {

    override suspend fun alertas(): ApiResult<List<Alert>> =
        safeApiCall { api.getAlerts().map { it.toDomain() } }

    override suspend fun marcarComoLido(id: Int): ApiResult<Alert> =
        safeApiCall { api.markAlertRead(id).toDomain() }
}
