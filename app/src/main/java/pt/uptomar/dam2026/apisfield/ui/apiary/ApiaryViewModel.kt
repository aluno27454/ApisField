package pt.uptomar.dam2026.apisfield.ui.apiary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.HiveRepository
import pt.uptomar.dam2026.apisfield.domain.model.Hive
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Carrega as colmeias do apiário [apiaryId]. O primeiro carregamento é feito ao criar o ViewModel.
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
            _state.update {
                when (result) {
                    is ApiResult.Success ->
                        it.withContent(if (result.data.isEmpty()) UiState.Empty else UiState.Success(result.data))
                    is ApiResult.Failure -> it.withFailure(result.error.message())
                }
            }
        }
    }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }
}
