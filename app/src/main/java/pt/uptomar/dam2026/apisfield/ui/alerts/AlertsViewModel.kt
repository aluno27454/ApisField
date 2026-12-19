package pt.uptomar.dam2026.apisfield.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.uptomar.dam2026.apisfield.data.remote.ApiResult
import pt.uptomar.dam2026.apisfield.data.remote.message
import pt.uptomar.dam2026.apisfield.data.repository.AlertRepository
import pt.uptomar.dam2026.apisfield.domain.model.Alert
import pt.uptomar.dam2026.apisfield.ui.common.ScreenUiState
import pt.uptomar.dam2026.apisfield.ui.common.UiState

/**
 * Carrega os alertas e marca-os como lidos. A lista vem do [AlertRepository], que a partilha com o
 * badge da barra inferior. O primeiro carregamento é feito ao criar o ViewModel.
 */
class AlertsViewModel(private val alerts: AlertRepository) : ViewModel() {

    private val _state = MutableStateFlow(ScreenUiState<List<Alert>>())
    val state: StateFlow<ScreenUiState<List<Alert>>> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            alerts.alerts.collect { list -> _state.update { it.copy(content = contentOf(list)) } }
        }
        refresh()
    }

    /** Volta a pedir os alertas. Se já houver uma lista no ecrã, ela continua visível durante o pedido. */
    fun refresh() {
        if (_state.value.isRefreshing) return

        _state.update { it.loading() }
        viewModelScope.launch {
            val result = alerts.refresh()
            _state.update {
                when (result) {
                    is ApiResult.Success -> it.withContent(contentOf(result.data))
                    is ApiResult.Failure -> it.withFailure(result.error.message())
                }
            }
        }
    }

    /**
     * Marca o [alert] como lido, ao tocar nele. Aparece lido logo, sem esperar pela API, porque o
     * detalhe da colmeia abre por cima no mesmo instante. Se a API falhar, aparece um aviso.
     */
    fun markAsRead(alert: Alert) {
        if (!alert.read) mark { alerts.markAsRead(alert.id) }
    }

    /** Marca todos os alertas como lidos, depois de o utilizador confirmar. */
    fun markAllAsRead() = mark { alerts.markAllAsRead() }

    /** A Snackbar já apareceu: sem isto, voltava a aparecer ao rodar o ecrã. */
    fun noticeShown() = _state.update { it.copy(notice = null) }

    private fun mark(request: suspend () -> ApiResult<Unit>) {
        viewModelScope.launch {
            val result = request()
            if (result is ApiResult.Failure) _state.update { it.copy(notice = result.error.message()) }
        }
    }

    /** A API já os manda por ordem, mas a ordem do ecrã não deve depender disso. */
    private fun contentOf(list: List<Alert>): UiState<List<Alert>> =
        if (list.isEmpty()) UiState.Empty else UiState.Success(list.sortedByDescending { it.timestamp })
}
