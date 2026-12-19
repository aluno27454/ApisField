package pt.uptomar.dam2026.apisfield.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.ApiService
import pt.uptomar.dam2026.apisfield.data.remote.safeApiCall
import pt.uptomar.dam2026.apisfield.data.remote.toDomain
import pt.uptomar.dam2026.apisfield.domain.model.Alert

/**
 * Alertas das colmeias do utilizador. A lista é partilhada: o separador Alertas e o badge da barra
 * inferior leem a mesma, por isso nunca mostram números diferentes.
 *
 * É uma interface para os ViewModels serem testados com uma versão falsa, sem rede.
 */
interface AlertRepository {
    /** Última lista conhecida, já com os que foram marcados como lidos. Não emite nada antes do primeiro [refresh]. */
    val alerts: Flow<List<Alert>>

    /** Quantos alertas faltam ler. */
    val unreadCount: Flow<Int>
        get() = alerts.map { list -> list.count { !it.read } }.distinctUntilChanged()

    /**
     * Pede os alertas à API e atualiza [alerts]. É este pedido que faz a API verificar as leituras
     * e gerar os alertas novos.
     */
    suspend fun refresh(): ApiResult<List<Alert>>

    /**
     * Marca o alerta [id] como lido. Aparece lido logo, sem esperar pela API; se ela falhar, volta
     * a ficar por ler.
     */
    suspend fun markAsRead(id: Int): ApiResult<Unit>

    /** Marca todos os alertas como lidos, da mesma forma que [markAsRead]. */
    suspend fun markAllAsRead(): ApiResult<Unit>

    /** Esquece os alertas, quando a sessão termina: o próximo utilizador não pode ver os do anterior. */
    fun clear()
}

/** Implementação real, sobre a API. Os alertas não ficam no Room: sem rede, não há leituras novas. */
class AlertRepositoryImpl(private val api: ApiService) : AlertRepository {

    /**
     * @property fromApi última resposta da API, ou null se ainda não houve nenhuma.
     * @property readIds alertas marcados como lidos na app. Guardam-se à parte porque uma lista pedida
     * antes de marcar pode chegar depois, ainda com o alerta por ler. Na API, um alerta lido nunca
     * volta a ficar por ler, por isso o que está aqui prevalece sempre.
     */
    private data class State(val fromApi: List<Alert>? = null, val readIds: Set<Int> = emptySet()) {
        val visible: List<Alert>?
            get() = fromApi?.map { if (it.id in readIds) it.copy(read = true) else it }
    }

    private val state = MutableStateFlow(State())

    override val alerts: Flow<List<Alert>> = state.mapNotNull { it.visible }.distinctUntilChanged()

    override suspend fun refresh(): ApiResult<List<Alert>> =
        when (val result = safeApiCall { api.getAlerts().map { it.toDomain() } }) {
            is ApiResult.Success -> {
                val updated = state.updateAndGet { it.copy(fromApi = result.data) }
                ApiResult.Success(updated.visible.orEmpty())
            }
            is ApiResult.Failure -> result
        }

    override suspend fun markAsRead(id: Int): ApiResult<Unit> =
        mark(setOf(id)) { api.markAlertRead(id) }

    override suspend fun markAllAsRead(): ApiResult<Unit> {
        // Só os que estão por ler: se a API falhar, os que já estavam lidos continuam lidos.
        val unread = state.value.visible.orEmpty().filter { !it.read }.map { it.id }.toSet()
        return mark(unread) { api.markAllAlertsRead() }
    }

    override fun clear() {
        state.value = State()
    }

    /** Mostra os alertas [ids] como lidos, faz o pedido [call] e volta atrás se ele não chegar ao fim. */
    private suspend fun mark(ids: Set<Int>, call: suspend () -> Unit): ApiResult<Unit> {
        state.update { it.copy(readIds = it.readIds + ids) }
        var done = false
        try {
            return safeApiCall(call).also { done = it is ApiResult.Success }
        } finally {
            // No finally, para cobrir também o cancelamento (o ecrã fechou a meio do pedido).
            if (!done) state.update { it.copy(readIds = it.readIds - ids) }
        }
    }
}
