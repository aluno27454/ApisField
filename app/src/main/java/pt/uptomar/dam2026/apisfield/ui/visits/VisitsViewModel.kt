package pt.uptomar.dam2026.apisfield.ui.visits

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.data.repository.VisitRepository
import pt.uptomar.dam2026.apisfield.domain.model.SyncState
import pt.uptomar.dam2026.apisfield.domain.model.Visit
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Estado da lista de visitas.
 *
 * @property screen a lista já filtrada, ou o carregamento, o vazio ou o erro.
 * @property filter o que está escolhido nos filtros.
 * @property apiaries apiários que se podem escolher.
 * @property hives colmeias que se podem escolher, só as do apiário escolhido.
 * @property pendingCount quantas visitas estão por enviar, contando as que os filtros escondem.
 * @property rejectedCount quantas a API recusou, à espera de serem corrigidas.
 * @property isSyncing se está a enviar as pendentes, a pedido do utilizador.
 */
data class VisitsUiState(
    val screen: ScreenUiState<List<Visit>> = ScreenUiState(),
    val filter: VisitFilter = VisitFilter(),
    val apiaries: List<FilterOption> = emptyList(),
    val hives: List<FilterOption> = emptyList(),
    val pendingCount: Int = 0,
    val rejectedCount: Int = 0,
    val isSyncing: Boolean = false,
)

/**
 * Lista de visitas com filtro por apiário e por colmeia.
 *
 * A lista vem do telemóvel e aparece logo, mesmo sem rede; o pedido à API, feito ao criar o
 * ViewModel, só a atualiza.
 *
 * @param initialHive colmeia já escolhida ao abrir, quando se vem do detalhe dela.
 */
class VisitsViewModel(
    initialHive: FilterOption?,
    private val visits: VisitRepository,
    private val hives: HiveRepository,
) : ViewModel() {

    /** Pedido à API: se está a decorrer e, se falhou, o erro e se já foi mostrado. */
    private data class Request(
        val isRunning: Boolean = false,
        @param:StringRes val error: Int? = null,
        val errorShown: Boolean = false,
    )

    /** Envio das pendentes: se está a decorrer e, se falhou, o erro que falta mostrar. */
    private data class Sync(val isRunning: Boolean = false, @param:StringRes val error: Int? = null)

    private val filter = MutableStateFlow(VisitFilter(hive = initialHive))
    private val sync = MutableStateFlow(Sync())
    private val request = MutableStateFlow(Request())

    val state: StateFlow<VisitsUiState> =
        combine(visits.visits, hives.cachedHives, filter, request, sync) { visits, hives, filter, request, sync ->
            VisitsUiState(
                screen = screen(visits, filter.apply(visits, hives), request).let { it.copy(notice = sync.error ?: it.notice) },
                filter = filter,
                apiaries = apiaryOptions(hives),
                hives = hiveOptions(hives, filter.apiary),
                pendingCount = visits.count { it.syncState == SyncState.PENDENTE },
                rejectedCount = visits.count { it.syncState == SyncState.ERRO },
                isSyncing = sync.isRunning,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, VisitsUiState(filter = filter.value))

    init {
        refresh()
    }

    /** Pede as visitas à API e, para os filtros, as colmeias. */
    fun refresh() {
        if (request.value.isRunning) return

        request.value = Request(isRunning = true)
        // As colmeias vão à parte: se só elas falharem, os filtros ficam com as que já havia.
        viewModelScope.launch { hives.hives() }
        viewModelScope.launch {
            val result = visits.refresh()
            request.value = Request(error = (result as? ApiResult.Failure)?.error?.message())
        }
    }

    /** Envia já as visitas pendentes, em vez de esperar pelo envio automático. */
    fun syncNow() {
        if (sync.value.isRunning) return

        sync.value = Sync(isRunning = true)
        viewModelScope.launch {
            val result = visits.sendPending()
            sync.value = Sync(error = (result as? ApiResult.Failure)?.error?.message())
        }
    }

    /** Mostra só as visitas das colmeias do apiário [option], ou de todos se for null. */
    fun selectApiary(option: FilterOption?) {
        viewModelScope.launch {
            val known = hives.cachedHives.first()
            filter.update { it.withApiary(option, known) }
        }
    }

    /** Mostra só as visitas da colmeia [option], ou de todas se for null. */
    fun selectHive(option: FilterOption?) = filter.update { it.copy(hive = option) }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() {
        // Se havia dois avisos, o do envio apareceu primeiro e o outro aparece a seguir.
        if (sync.value.error != null) sync.update { it.copy(error = null) }
        else request.update { it.copy(errorShown = true) }
    }

    /**
     * Sem nada para mostrar, o ecrã fica a carregar até a API responder. Se ela falhar, só é um erro
     * quando não há nenhuma visita no telemóvel; se as houver, a lista serve e o erro é só um aviso.
     */
    private fun screen(all: List<Visit>, shown: List<Visit>, request: Request): ScreenUiState<List<Visit>> {
        val content = when {
            shown.isNotEmpty() -> UiState.Success(shown)
            request.isRunning -> UiState.Loading
            all.isEmpty() && request.error != null -> UiState.Error(request.error)
            else -> UiState.Empty
        }
        val notice = request.error.takeIf { content !is UiState.Error && !request.errorShown }
        return ScreenUiState(content, request.isRunning, notice)
    }
}
