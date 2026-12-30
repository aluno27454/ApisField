package pt.uptomar.dam2026.apisfield.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.ApiaryRepository
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.DashboardSummary
import pt.uptomar.dam2026.apisfield.domain.model.Apiary
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Dados do painel já prontos a desenhar.
 *
 * @property summary contagens de todas as colmeias do utilizador (de todos os apiários).
 * @property apiaries a lista do ecrã; as colmeias de cada um abrem-se noutro ecrã.
 */
data class DashboardData(val summary: DashboardSummary, val apiaries: List<Apiary>)

/**
 * Carrega os apiários e as colmeias e calcula o resumo. O primeiro carregamento é feito ao criar
 * o ViewModel.
 *
 * As colmeias só servem para o resumo do topo: a lista do ecrã é a dos apiários.
 *
 * Sem rede, mostra as listas guardadas no telemóvel da última vez que os pedidos correram bem
 * ([ScreenUiState.withoutConnection]).
 */
class DashboardViewModel(
    private val hives: HiveRepository,
    private val apiaries: ApiaryRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScreenUiState<DashboardData>())
    val state: StateFlow<ScreenUiState<DashboardData>> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Volta a pedir os dados. Se já houver uma lista no ecrã, ela continua visível durante os pedidos. */
    fun refresh() {
        if (_state.value.isRefreshing) return

        _state.update { it.loading() }
        viewModelScope.launch {
            // Os dois pedidos em paralelo: o ecrã espera pelo mais lento, e não pela soma dos dois.
            val apiariesRequest = async { apiaries.apiaries() }
            val hivesRequest = async { hives.hives() }
            val apiariesResult = apiariesRequest.await()
            val hivesResult = hivesRequest.await()

            val error = (apiariesResult as? ApiResult.Failure)?.error ?: (hivesResult as? ApiResult.Failure)?.error
            if (error == ApiError.NoConnection) {
                val saved = saved()
                _state.update { it.withoutConnection(saved) }
                return@launch
            }
            _state.update {
                if (error != null) it.withFailure(error.message())
                else it.withContent(
                    contentOf(
                        (apiariesResult as ApiResult.Success).data,
                        (hivesResult as ApiResult.Success).data,
                    )
                )
            }
        }
    }

    /** O ecrã saiu de vista para outro ecrã (ver [screenShown]). Fica aqui porque o ViewModel sobrevive a rodar o telemóvel. */
    private var wasHidden = false

    /** O ecrã deixou de estar à vista. Não se chama ao rodar o telemóvel, porque o ecrã não sai. */
    fun screenHidden() {
        wasHidden = true
    }

    /**
     * O ecrã voltou a estar à vista. Se tinha saído e estava sem ligação, tenta outra vez, para a
     * faixa não ficar a dizer "Sem ligação" quando a ligação já voltou noutro ecrã. Ao abrir o ecrã
     * ou ao rodar o telemóvel não faz nada.
     */
    fun screenShown() {
        if (!wasHidden) return
        wasHidden = false
        if (_state.value.isOffline) refresh()
    }

    /** O painel feito com as listas guardadas no telemóvel, ou null se não houver apiários guardados. */
    private suspend fun saved(): UiState<DashboardData>? {
        val savedApiaries = apiaries.cachedApiaries.first()
        return if (savedApiaries.isEmpty()) null else contentOf(savedApiaries, hives.cachedHives.first())
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }

    /** Sem apiários não há nada para mostrar. Um apiário sem colmeias aparece na mesma. */
    private fun contentOf(apiaries: List<Apiary>, hives: List<Hive>): UiState<DashboardData> =
        if (apiaries.isEmpty()) UiState.Empty
        else UiState.Success(DashboardData(DashboardSummary.of(hives), apiaries))
}
