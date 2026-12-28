package pt.uptomar.dam2026.apisfield.ui.apiary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiError
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Carrega as colmeias do apiário [apiaryId]. O primeiro carregamento é feito ao criar o ViewModel.
 *
 * Sem rede, mostra as colmeias deste apiário que estão guardadas no telemóvel (a lista completa,
 * que o painel guarda; ver [HiveRepository.cachedHives]).
 */
class ApiaryViewModel(private val apiaryId: Int, private val hives: HiveRepository) : ViewModel() {

    private val _state = MutableStateFlow(ScreenUiState<List<Hive>>())
    val state: StateFlow<ScreenUiState<List<Hive>>> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Volta a pedir as colmeias. Se já houver uma lista no ecrã, ela continua visível durante o pedido. */
    fun refresh() {
        if (_state.value.isRefreshing) return

        _state.update { it.loading() }
        viewModelScope.launch {
            val result = hives.hivesOfApiary(apiaryId)
            val saved = if (result is ApiResult.Failure && result.error == ApiError.NoConnection) saved() else null
            _state.update {
                when {
                    result is ApiResult.Success -> it.withContent(contentOf(result.data))
                    result is ApiResult.Failure && result.error == ApiError.NoConnection -> it.withoutConnection(saved)
                    else -> it.withFailure((result as ApiResult.Failure).error.message())
                }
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

    /**
     * As colmeias deste apiário guardadas no telemóvel, ou null se não houver nenhuma lista guardada.
     * Se a lista guardada não tiver colmeias deste apiário, é porque ele não as tem: fica vazio.
     */
    private suspend fun saved(): UiState<List<Hive>>? {
        val all = hives.cachedHives.first()
        return if (all.isEmpty()) null else contentOf(all.filter { it.apiaryId == apiaryId })
    }

    private fun contentOf(list: List<Hive>): UiState<List<Hive>> =
        if (list.isEmpty()) UiState.Empty else UiState.Success(list)

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }
}
